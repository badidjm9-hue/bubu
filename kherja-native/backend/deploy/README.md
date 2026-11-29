# BUBU backend — deploy files (Phase 6)

Production runtime files for the Node server (`backend/server/`, zero npm
dependencies). Nothing here holds a secret and nothing invents a hostname:
every deployment-specific value is a `<...>` placeholder (or an environment
variable) that must be supplied for the real host.

## Files

| File | What it is |
|---|---|
| `kherja.service` | systemd unit: runs `node server.js`, `Restart=always`, logs to the journal. Alternative to PM2 — use one, not both. |
| `ecosystem.config.js` | PM2 ecosystem file (alternative to systemd). Reads all values from the environment; no secrets inside. |
| `nginx/kherja.conf` | nginx reverse proxy: HTTPS (Let's Encrypt), proxy to `127.0.0.1:<KHERJA_PORT>`, security headers, rate-limit zone for `/api/v1/auth/*`, `/admin` restricted by IP allow-list. |
| `deploy.sh` | Deploy script: pre-flight checks (Node ≥ 24, env file present, `TOKEN_SECRET` set, `DEMO_OTP` not `true`), copies `backend/server/` to the host (never any `.env`, never the live DB), substitutes placeholders, installs + restarts the service, installs nginx config, then polls `/health` until it answers 200 — and fails loudly if anything goes wrong. |

## Values you must supply (nothing below is invented)

| Variable | Meaning | Example format (yours will differ) |
|---|---|---|
| `KHERJA_HOME` | Directory the backend is copied to on the host | `/opt/kherja` |
| `KHERJA_USER` | Linux user running the service | `kherja` |
| `NODE_BIN` | Full path to Node ≥ 24 | `/usr/bin/node` |
| `ENV_FILE` | Full path to the production env file (mode 0600) | `/opt/kherja/.env` |
| `KHERJA_PORT` | Port the server listens on | `8080` |
| `API_DOMAIN` | Public API hostname (register it; `.com.dz` for e-commerce rules) | `api.<your-domain>` |
| `ADMIN_IP_1` | Office/VPN IP or CIDR allowed to open `/admin` | `203.0.113.10/32` |
| `SOURCE_DIR` | Repo checkout containing `backend/` (deploy.sh default: repo root) | `/path/to/kherja-native` |
| `MANAGER` | `systemd` (default) or `pm2` | `systemd` |

The env file itself is created on the host from
`backend/server/.env.example` — every value there is empty on purpose.
See `backend/RELEASE_CHECKLIST.md` for the full ordered launch steps and
`backend/PRODUCTION.md` for provider accounts, the Postgres path, backups
and monitoring.

## Quick start (systemd path)

```bash
# On the host, as root (or a user with sudo):
KHERJA_HOME=/opt/kherja KHERJA_USER=kherja ENV_FILE=/opt/kherja/.env \
API_DOMAIN=api.<your-domain> ADMIN_IP_1=<office-ip> \
SOURCE_DIR=/path/to/kherja-native ./deploy.sh
# TLS (once): sudo certbot --nginx -d api.<your-domain>
# Check: curl https://api.<your-domain>/health
```

## PM2 path

```bash
npm install -g pm2
set -a; . /opt/kherja/.env; set +a
KHERJA_HOME=/opt/kherja pm2 start ecosystem.config.js --env production
pm2 save && pm2 startup
```

## Notes

- The server is a single process with one SQLite file: PM2 must stay at
  `instances: 1` / `exec_mode: 'fork'` (never cluster) until the Postgres
  migration in `PRODUCTION.md` §2.4 is done.
- `deploy.sh` never backs up the DB and never creates secrets — do the
  backup first (see `RELEASE_CHECKLIST.md` step 8) and create the env file
  by hand on the host.
- `deploy.sh` refuses to run if `TOKEN_SECRET` is unset or `DEMO_OTP=true`
  in the env file. That is deliberate: demo OTP in production lets anyone
  log in as anyone.
