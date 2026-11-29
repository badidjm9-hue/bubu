// BUBU API — PM2 ecosystem file (Phase 6).
//
// ALTERNATIVE to the systemd unit (backend/deploy/kherja.service): use ONE
// process manager, not both. Pick PM2 if the host has no systemd (or the
// team already runs PM2); pick systemd otherwise.
//
// Usage:
//   1. Copy this file to the server (it lives in backend/deploy/ in the repo).
//   2. Create the production env file (see backend/server/.env.example —
//      every value EMPTY there on purpose; fill it on the server only,
//      mode 0600). Point KHERJA_ENV_FILE below at it, or export the
//      variables in the shell before `pm2 start`.
//   3. npm install -g pm2
//   4. pm2 start ecosystem.config.js --env production
//   5. pm2 save && pm2 startup   (follow the printed command so PM2
//      restarts on boot)
//   6. curl http://127.0.0.1:<PORT>/health   (PORT from the env file)
//
// Every deployment-specific value comes from the environment — nothing is
// hardcoded here except safe defaults. No secrets in this file: secrets
// live in the env file / host secret store only. DEMO_OTP must be
// unset/false in production; the server refuses to start in production
// without TOKEN_SECRET.
'use strict';

const path = require('node:path');

// Directory the backend was copied to on the host, e.g. /opt/kherja.
// Override with KHERJA_HOME; defaults to the repo layout (this file is in
// backend/deploy/, so two levels up is the backend/ parent — adjust if the
// layout on the host differs).
const KHERJA_HOME = process.env.KHERJA_HOME || path.resolve(__dirname, '..', '..');

module.exports = {
  apps: [
    {
      name: 'kherja-api',
      // Zero npm dependencies: plain `node server.js`, no build step.
      script: path.join(KHERJA_HOME, 'backend', 'server', 'server.js'),
      cwd: path.join(KHERJA_HOME, 'backend', 'server'),
      interpreter: process.env.NODE_BIN || 'node',
      instances: 1, // Single process: the server uses one SQLite file.
      exec_mode: 'fork', // Never 'cluster' while the DB is SQLite.
      autorestart: true,
      restart_delay: 5000,
      max_restarts: 5,
      min_uptime: '10s',
      watch: false, // Never watch in production.
      env: {
        NODE_ENV: 'development',
        PORT: process.env.PORT || '8080',
      },
      env_production: {
        NODE_ENV: 'production',
        PORT: process.env.PORT || '8080',
        // KHERJA_DB, TOKEN_SECRET, DEMO_OTP, CORS_ORIGINS and every
        // provider variable are read from the process environment / the
        // env file (KHERJA_ENV_FILE). They are deliberately NOT listed
        // here: this file is committed to the repo and must never hold
        // a secret. Load them before starting PM2, e.g.:
        //   set -a; . /opt/kherja/.env; set +a; pm2 start ecosystem.config.js --env production
        // or use your host's secret store / dashboard.
        // Phase 8: production REQUIRES DB_DRIVER=postgres + DATABASE_URL
        // (or PGDATABASE/PGHOST/PGPORT/PGUSER/PGPASSWORD) in that env
        // file — NODE_ENV=production refuses to start on SQLite, and
        // there is no silent fallback. See backend/server/.env.example.
      },
      // Logs: PM2 captures stdout/stderr. Rotate them (pm2-logrotate) or
      // the host's log retention — never log OTP codes/tokens/secrets
      // (the server already avoids this).
      error_file: process.env.PM2_ERROR_LOG || path.join(KHERJA_HOME, 'logs', 'kherja-api-error.log'),
      out_file: process.env.PM2_OUT_LOG || path.join(KHERJA_HOME, 'logs', 'kherja-api-out.log'),
      merge_logs: true,
      log_date_format: 'YYYY-MM-DD HH:mm:ss Z',
    },
  ],
};
