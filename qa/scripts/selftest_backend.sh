#!/usr/bin/env bash
# Local self-test of the QA backend + driver actor, with NO emulator: a tester PASSENGER is played through the API,
# the driver actor answers, and the result is checked. Run this before pushing changes to driver_actor.js / start_backend.sh.
# Exits non-zero when anything does not behave as the real backend should.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
export PORT="${PORT:-18080}" QA_API="http://127.0.0.1:${PORT:-18080}/api/v1" QA_WORK="$(mktemp -d)"
trap 'kill "$(cat "$QA_WORK/server.pid" 2>/dev/null)" 2>/dev/null || true' EXIT
"$HERE/start_backend.sh" > "$QA_WORK/start.log"; cat "$QA_WORK/start.log"
TOKEN_OTP="${TESTER_OTP:-2468}"
pass() { echo "PASS  $*"; }; fail() { echo "FAIL  $*"; exit 1; }
j() { python3 -c "import sys,json; d=json.load(sys.stdin); print(eval(sys.argv[1]))" "$1"; }
curl -fsS -X POST -H 'Content-Type: application/json' -d '{"phone":"+213555010001","purpose":"login"}' "$QA_API/auth/phone/send-otp" > /dev/null
PTOK=$(curl -fsS -X POST -H 'Content-Type: application/json' -d "{\"phone\":\"+213555010001\",\"otp\":\"$TOKEN_OTP\"}" "$QA_API/auth/login" | j "d['access_token']")
[ -n "$PTOK" ] && pass "tester passenger signs in" || fail "tester passenger sign-in"
ride() { curl -fsS -X POST -H 'Content-Type: application/json' -H "Authorization: Bearer $PTOK" \
  -d '{"pickup":{"address_text":"QA Pickup","latitude":36.7538,"longitude":3.0588},"dropoff":{"address_text":"QA Dropoff","latitude":36.7700,"longitude":3.0900},"vehicle_type":"car","payment_method":"cash"}' "$QA_API/rides" | j "d['id']"; }
# 1) counter-offer path
R1=$(ride); [ -n "$R1" ] && pass "ride created ($R1)" || fail "ride creation"
MODE=counter TIMEOUT_S=30 RESULT_FILE="$QA_WORK/counter.json" node "$HERE/driver_actor.js" > "$QA_WORK/counter.log" 2>&1 && pass "driver actor sent a counter-offer" || { cat "$QA_WORK/counter.log"; fail "driver actor (counter)"; }
OFFERS=$(curl -fsS -H "Authorization: Bearer $PTOK" "$QA_API/rides/$R1/offers" | j "len(d['data'])")
[ "$OFFERS" -ge 1 ] && pass "passenger sees $OFFERS offer(s) on the ride" || fail "no offer visible to the passenger"
OFFER_ID=$(curl -fsS -H "Authorization: Bearer $PTOK" "$QA_API/rides/$R1/offers" | j "d['data'][-1]['id']")
ST=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' -H "Authorization: Bearer $PTOK" -d '{}' "$QA_API/rides/$R1/offers/$OFFER_ID/accept")
[ "$ST" = "200" ] || [ "$ST" = "201" ] && pass "passenger accepts the counter-offer (HTTP $ST)" || fail "accept counter-offer returned HTTP $ST"
# 2) cancellation path
R2=$(ride)
ST=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' -H "Authorization: Bearer $PTOK" -d '{"reason":"changed_plans"}' "$QA_API/rides/$R2/cancel")
[ "$ST" = "200" ] && pass "ride cancelled (HTTP 200)" || fail "cancel returned HTTP $ST"
# 3) direct acceptance path
R3=$(ride)
MODE=accept TIMEOUT_S=30 RESULT_FILE="$QA_WORK/accept.json" node "$HERE/driver_actor.js" > "$QA_WORK/accept.log" 2>&1 && pass "driver actor accepted a request" || { cat "$QA_WORK/accept.log"; fail "driver actor (accept)"; }
echo "SELFTEST OK"
