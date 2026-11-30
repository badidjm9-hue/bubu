#!/usr/bin/env bash
# BUBU backend — deploy script (Phase 6).
#
# Deploys backend/server/ to a host and restarts it, then verifies /health.
# Fails loudly (set -euo pipefail + explicit checks) on any error: a failed
# deploy must never silently leave the old code running.
#
# Usage (run ON the target host, or from a machine that can copy to it):
#   KHERJA_HOME=/opt/kherja \
#   KHERJA_USER=kherja \
#   ENV_FILE=/opt/kherja/.env \
#   API_DOMAIN=api.<your-domain> \
#   ADMIN_IP_1=203.0.113.10/32 \
#   KHERJA_PORT=8080 \
#   SOURCE_DIR=/path/to/kherja-native \
#   MANAGER=systemd            # or: pm2
#   ./deploy.sh
#
# What it does:
#   1. Checks Node >= 24, and that SOURCE_DIR/backend/server/server.js exists.
#   2. Copies backend/server/ (+ backend/openapi.yaml, backend/PRODUCTION.md)
#      into <KHERJA_HOME>/backend/ — WITHOUT any .env (never copy a filled
#      .env from a laptop; the env file must already exist on the host at
#      <ENV_FILE>, mode 0600, owned by <KHERJA_USER>).
#   3. Refuses to proceed if the env file is missing, if TOKEN_SECRET is
#      unset/empty, or if DEMO_OTP=true (demo OTP in production lets anyone
#      log in as anyone).
#   4. Substitutes the <...> placeholders in kherja.service / nginx config
#      from the variables above and installs them (systemd path) or starts
#      PM2 (pm2 path). Requires root/sudo for the systemd/nginx steps.
#   5. Restarts the service and polls /health until it answers 200 with
#      "status":"ok" (up to 30 s), then prints the providers block.
#   6. Exits non-zero — and says so — if any step fails.
#
# What it does NOT do (needs the user / a human decision):
#   - It does NOT create the env file or any secret (see
#     backend/server/.env.example — every value empty on purpose).
#   - It does NOT obtain the TLS certificate (run certbot, see the nginx
#     config header) and does NOT choose/register the domain.
#   - It does NOT migrate SQLite -> Postgres (see PRODUCTION.md §2.4) and
#     does NOT back up the DB (do that before deploying — see
#     backend/RELEASE_CHECKLIST.md).
#   - It does NOT run the test suites (run them on a copy DB first:
#     node test-providers.js && node test-security.js, and test-smoke.js
#     against a scratch server — see backend/RELEASE_CHECKLIST.md).
set -euo pipefail

# --- Deployment-specific values: set them as environment variables. -------
# No hostname, IP, user or path is invented here: every one of these must be
# supplied for the real host. Defaults below are only the conventional
# values; passing them explicitly is recommended.
KHERJA_HOME="${KHERJA_HOME:-/opt/kherja}"
KHERJA_USER="${KHERJA_USER:-kherja}"
ENV_FILE="${ENV_FILE:-$KHERJA_HOME/.env}"
API_DOMAIN="${API_DOMAIN:-}"          # REQUIRED: e.g. api.<your-domain>
ADMIN_IP_1="${ADMIN_IP_1:-}"          # REQUIRED: office/VPN IP/CIDR for /admin
KHERJA_PORT="${KHERJA_PORT:-8080}"
SOURCE_DIR="${SOURCE_DIR:-$(cd "$(dirname "$0")/../.." && pwd)}"
MANAGER="${MANAGER:-systemd}"         # systemd | pm2
NODE_BIN="${NODE_BIN:-$(command -v node || true)}"

fail() { echo "DEPLOY FAILED: $*" >&2; exit 1; }
info() { echo "[deploy] $*"; }

[ -n "$API_DOMAIN" ] || fail "API_DOMAIN is not set (e.g. API_DOMAIN=api.<your-domain>)"
[ -n "$ADMIN_IP_1" ] || fail "ADMIN_IP_1 is not set (office/VPN IP allowed to open /admin)"
[ -n "$NODE_BIN" ] || fail "node not found in PATH (NODE_BIN unset and no node binary)"
[ -f "$SOURCE_DIR/backend/server/server.js" ] || fail "SOURCE_DIR=$SOURCE_DIR does not contain backend/server/server.js"
[ -f "$ENV_FILE" ] || fail "env file not found: $ENV_FILE — create it on the host first (see backend/server/.env.example); this script never creates secrets"

# --- Pre-flight: Node version + production safety checks -------------------
NODE_MAJOR="$("$NODE_BIN" --version | sed 's/^v//; s/\..*//')"
[ "$NODE_MAJOR" -ge 24 ] || fail "node >= 24 is required (found $($NODE_BIN --version))"
info "node $($NODE_BIN --version) ok; source=$SOURCE_DIR; target=$KHERJA_HOME"

# Read the env file WITHOUT printing it (it holds secrets). Only the two
# safety-critical keys are checked, by name, never echoed.
if ! grep -qE '^TOKEN_SECRET=[^[:space:]]+' "$ENV_FILE"; then
  fail "TOKEN_SECRET is unset/empty in $ENV_FILE — the server refuses to start in production without it (generate: openssl rand -hex 32)"
fi
if grep -qE '^DEMO_OTP=true' "$ENV_FILE"; then
  fail "DEMO_OTP=true in $ENV_FILE — demo OTP must be unset/false in production"
fi
info "env file present; TOKEN_SECRET set; DEMO_OTP not enabled"

# --- Copy the code (never the .env) ----------------------------------------
info "copying backend/ to $KHERJA_HOME/backend/"
mkdir -p "$KHERJA_HOME/backend/server" "$KHERJA_HOME/logs"
# rsync if available (preserves the tree, deletes stale files in server/),
# otherwise a plain recursive copy. Excludes: any .env, the live DB, backups.
if command -v rsync >/dev/null 2>&1; then
  rsync -a --delete \
    --exclude '.env' --exclude 'kherja.db' --exclude 'kherja.db.bak-*' \
    "$SOURCE_DIR/backend/server/" "$KHERJA_HOME/backend/server/"
else
  cp -a "$SOURCE_DIR/backend/server/." "$KHERJA_HOME/backend/server/"
  rm -f "$KHERJA_HOME/backend/server/.env"
fi
cp -a "$SOURCE_DIR/backend/openapi.yaml" "$SOURCE_DIR/backend/PRODUCTION.md" "$KHERJA_HOME/backend/" 2>/dev/null || true
cp -a "$SOURCE_DIR/backend/deploy/" "$KHERJA_HOME/backend/deploy/" 2>/dev/null || true
# The live DB stays where it is (KHERJA_DB in the env file). If this is a
# first install there is no DB yet — the server seeds one on first start.
chown -R "$KHERJA_USER:$KHERJA_USER" "$KHERJA_HOME" 2>/dev/null || info "chown skipped (not root?) — ensure $KHERJA_USER owns $KHERJA_HOME"

# --- Install + restart via the chosen process manager ----------------------
if [ "$MANAGER" = "systemd" ]; then
  info "installing systemd unit (substituting placeholders)"
  sed -e "s|<KHERJA_HOME>|$KHERJA_HOME|g" \
      -e "s|<KHERJA_USER>|$KHERJA_USER|g" \
      -e "s|<NODE_BIN>|$NODE_BIN|g" \
      -e "s|<ENV_FILE>|$ENV_FILE|g" \
      -e "s|<KHERJA_PORT>|$KHERJA_PORT|g" \
      "$SOURCE_DIR/backend/deploy/kherja.service" > /tmp/kherja.service
  grep -qE '<(KHERJA_HOME|KHERJA_USER|NODE_BIN|ENV_FILE|KHERJA_PORT)>' /tmp/kherja.service && fail "unsubstituted <...> placeholder left in kherja.service — check KHERJA_HOME/KHERJA_USER/NODE_BIN/ENV_FILE/KHERJA_PORT"
  sudo cp /tmp/kherja.service /etc/systemd/system/kherja.service
  sudo systemctl daemon-reload
  sudo systemctl enable kherja
  sudo systemctl restart kherja
elif [ "$MANAGER" = "pm2" ]; then
  command -v pm2 >/dev/null 2>&1 || fail "pm2 not found — run: npm install -g pm2"
  info "starting with PM2 (env from $ENV_FILE)"
  # Load the env file into this shell only (not printed), then start PM2.
  set -a; . "$ENV_FILE"; set +a
  export KHERJA_HOME
  (cd "$KHERJA_HOME/backend/server" && pm2 start "$SOURCE_DIR/backend/deploy/ecosystem.config.js" --env production --update-env)
  pm2 save
else
  fail "MANAGER must be 'systemd' or 'pm2' (got '$MANAGER')"
fi

# --- nginx (only if the template was supplied and nginx exists) ------------
if [ -f "$SOURCE_DIR/backend/deploy/nginx/kherja.conf" ] && command -v nginx >/dev/null 2>&1; then
  info "installing nginx config for $API_DOMAIN"
  sed -e "s|<API_DOMAIN>|$API_DOMAIN|g" \
      -e "s|<KHERJA_PORT>|$KHERJA_PORT|g" \
      -e "s|<ADMIN_IP_1>|$ADMIN_IP_1|g" \
      "$SOURCE_DIR/backend/deploy/nginx/kherja.conf" > /tmp/kherja-nginx.conf
  grep -qE '<(API_DOMAIN|KHERJA_PORT|ADMIN_IP_1)>' /tmp/kherja-nginx.conf && fail "unsubstituted placeholder left in nginx config"
  sudo cp /tmp/kherja-nginx.conf /etc/nginx/sites-available/kherja
  sudo ln -sf /etc/nginx/sites-available/kherja /etc/nginx/sites-enabled/kherja
  sudo nginx -t || fail "nginx -t failed — fix the config before reloading"
  sudo systemctl reload nginx
  info "nginx reloaded (TLS: run certbot --nginx -d $API_DOMAIN if not done yet)"
else
  info "nginx step skipped (no nginx binary or no template found) — configure the reverse proxy manually per backend/deploy/nginx/kherja.conf"
fi

# --- Verify: /health must answer 200 with status ok -------------------------
info "waiting for /health on 127.0.0.1:$KHERJA_PORT ..."
HEALTH_OK=0
for i in $(seq 1 30); do
  if curl -fsS "http://127.0.0.1:$KHERJA_PORT/health" 2>/dev/null | grep -q '"status":"ok"'; then
    HEALTH_OK=1; break
  fi
  sleep 1
done
[ "$HEALTH_OK" = "1" ] || fail "server did not become healthy on 127.0.0.1:$KHERJA_PORT/health within 30 s — check: systemctl status kherja (or pm2 logs kherja-api) and journalctl -u kherja"
info "health check passed:"
curl -s "http://127.0.0.1:$KHERJA_PORT/health"; echo
echo "DEPLOY OK: BUBU API is running from $KHERJA_HOME/backend/server on port $KHERJA_PORT behind $API_DOMAIN"
