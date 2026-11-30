#!/bin/bash
# KHERJA live smoke test — run against a server on :8080. Prints real statuses.
B=http://localhost:8080/api/v1
J() { python3 -c "import sys,json; d=json.load(sys.stdin); print(json.dumps({k:d.get(k) for k in sys.argv[1:] if k in d}, ensure_ascii=False))" "$@"; }
HDR() { echo "--- $1"; }

# helper: login a phone, print token to stdout
login() {
  local phone="$1"
  curl -s -X POST $B/auth/phone/send-otp -H 'Content-Type: application/json' -d "{\"phone\":\"$phone\",\"purpose\":\"login\"}" > /dev/null
  curl -s -X POST $B/auth/phone/verify-otp -H 'Content-Type: application/json' -d "{\"phone\":\"$phone\",\"otp\":\"123456\"}" | python3 -c "import sys,json; print(json.load(sys.stdin)['access_token'])"
}

HDR "TEST 1a: send OTP for new test phone +213555111222"
curl -s -w '\nHTTP %{http_code}\n' -X POST $B/auth/phone/send-otp -H 'Content-Type: application/json' -d '{"phone":"+213555111222","purpose":"login"}'

HDR "TEST 1b: verify OTP -> tokens (new user auto-created)"
TEST_TOKEN=$(login +213555111222)
echo "token prefix: ${TEST_TOKEN:0:20}... len=${#TEST_TOKEN}"
curl -s -w '\nHTTP %{http_code}\n' $B/users/me -H "Authorization: Bearer $TEST_TOKEN" | head -c 400; echo

HDR "TEST 1c: seed users login — Samira / Karim / Admin"
SAMIRA=$(login +213555123456); KARIM=$(login +213555987654); ADMIN=$(login +213555000000)
echo "samira ok=${#SAMIRA} karim ok=${#KARIM} admin ok=${#ADMIN}"
curl -s $B/users/me -H "Authorization: Bearer $SAMIRA" | python3 -c "import sys,json; d=json.load(sys.stdin); print('samira:', d['full_name'], d['role'])"
curl -s $B/drivers/me -H "Authorization: Bearer $KARIM" | python3 -c "import sys,json; d=json.load(sys.stdin); print('karim:', d['user']['full_name'], d['approval_status'], d['vehicle']['make'], d['vehicle']['model'], d['vehicle']['plate_number'])"

HDR "TEST 2: negotiated ride — propose 700, counter 800, accept"
RIDE_JSON=$(curl -s -w '\n%{http_code}' -X POST $B/rides -H "Authorization: Bearer $SAMIRA" -H 'Content-Type: application/json' -H "Idempotency-Key: 11111111-2222-3333-4444-555555555501" -d '{"pickup":{"address_text":"Hay Hydra, Algiers","latitude":36.745,"longitude":3.05},"dropoff":{"address_text":"Grande Poste, Algiers","latitude":36.771,"longitude":3.059},"vehicle_type":"car","payment_method":"cash","proposed_fare":700}')
echo "$RIDE_JSON" | tail -1 | xargs echo "HTTP"
RIDE_ID=$(echo "$RIDE_JSON" | head -n -1 | python3 -c "import sys,json; d=json.load(sys.stdin); print(d['id']); print('status:', d['status'], 'fare:', d['fare_dzd'], file=sys.stderr)")
echo "ride_id=$RIDE_ID"
KARIM_PROFILE=$(curl -s $B/drivers/me -H "Authorization: Bearer $KARIM" | python3 -c "import sys,json; print(json.load(sys.stdin)['id'])")
OFFER_JSON=$(curl -s -w '\n%{http_code}' -X POST $B/rides/$RIDE_ID/counter-offer -H "Authorization: Bearer $KARIM" -H 'Content-Type: application/json' -d "{\"counter_fare\":800,\"driver_id\":\"$KARIM_PROFILE\"}")
echo "$OFFER_JSON" | tail -1 | xargs echo "HTTP counter-offer"
OFFER_ID=$(echo "$OFFER_JSON" | head -n -1 | python3 -c "import sys,json; d=json.load(sys.stdin); print(d['id'])")
echo "offer_id=$OFFER_ID"
curl -s -w '\nHTTP %{http_code}\n' $B/rides/$RIDE_ID -H "Authorization: Bearer $SAMIRA" | python3 -c "import sys,json; d=json.load(sys.stdin); print('after counter: status=', d['status'])"
curl -s -w '\nHTTP %{http_code}\n' -X POST $B/rides/$RIDE_ID/offers/$OFFER_ID/accept -H "Authorization: Bearer $SAMIRA" | python3 -c "import sys,json; d=json.load(sys.stdin); print('after accept: status=', d['status'], 'fare=', d['fare_dzd'], 'driver_id set=', bool(d['driver_id']))"
curl -s $B/rides/$RIDE_ID/offers -H "Authorization: Bearer $SAMIRA" | python3 -c "import sys,json; d=json.load(sys.stdin); print('offers:', [(o['kind'], o['fare_dzd'], o['status']) for o in d['data']])"

HDR "TEST 2b: idempotency replay (same key, same body) -> Idempotency-Replayed"
curl -s -i -X POST $B/rides -H "Authorization: Bearer $SAMIRA" -H 'Content-Type: application/json' -H "Idempotency-Key: 11111111-2222-3333-4444-555555555501" -d '{"pickup":{"address_text":"Hay Hydra, Algiers","latitude":36.745,"longitude":3.05},"dropoff":{"address_text":"Grande Poste, Algiers","latitude":36.771,"longitude":3.059},"vehicle_type":"car","payment_method":"cash","proposed_fare":700}' | grep -i -E 'HTTP|idempotency-replayed' ; echo "(replay must NOT create a second ride — see DB check below)"

HDR "TEST 3: goods delivery category food"
curl -s -w '\nHTTP %{http_code}\n' -X POST $B/goods-deliveries -H "Authorization: Bearer $SAMIRA" -H 'Content-Type: application/json' -d '{"category":"food","pickup_address":"Hay Hydra, Algiers","dropoff_address":"Grande Poste, Algiers","description":"Lunch order","weight_kg":1.5,"fare":500}' | python3 -c "import sys,json; d=json.load(sys.stdin); print('category:', d['category'], 'fare:', d['fare'], 'status:', d['status'], 'pin returned:', d.get('delivery_pin'))"

HDR "TEST 4: offline request (SMS) — requires auth (phone must match account) or gateway secret"
OFF_JSON=$(curl -s -w '\n%{http_code}' -X POST $B/offline-requests -H "Authorization: Bearer $SAMIRA" -H 'Content-Type: application/json' -d '{"phone":"+213555123456","pickup":"Hay Hydra","dropoff":"Grande Poste","vehicle_type":"car","proposed_fare":700,"channel":"sms"}')
echo "$OFF_JSON" | tail -1 | xargs echo HTTP
OFF_ID=$(echo "$OFF_JSON" | head -n -1 | python3 -c "import sys,json; d=json.load(sys.stdin); print(d['id']); print('status:', d['status']); print('sms_text:', d['sms_text'])")
curl -s -w '\nHTTP %{http_code}\n' $B/offline-requests/$OFF_ID -H "Authorization: Bearer $SAMIRA" | python3 -c "import sys,json; d=json.load(sys.stdin); print('GET offline:', d['status'], '|', d['sms_text'])"
curl -s -o /dev/null -w 'unauthenticated offline intake HTTP %{http_code} (expect 401)\n' -X POST $B/offline-requests -H 'Content-Type: application/json' -d '{"phone":"+213555123456","pickup":"Hay Hydra","dropoff":"Grande Poste","vehicle_type":"car","proposed_fare":700,"channel":"sms"}'

HDR "TEST 5: create test user then DELETE /users/me with OTP"
DEL_TOKEN=$(login +213555777888)
curl -s -X POST $B/auth/phone/send-otp -H 'Content-Type: application/json' -d '{"phone":"+213555777888","purpose":"login"}' > /dev/null
curl -s -w '\nHTTP %{http_code}\n' -X DELETE $B/users/me -H "Authorization: Bearer $DEL_TOKEN" -H 'Content-Type: application/json' -d '{"otp":"123456"}'
echo "after delete, GET /users/me with old token:"
curl -s -w '\nHTTP %{http_code}\n' $B/users/me -H "Authorization: Bearer $DEL_TOKEN" | head -c 200; echo

HDR "TEST 6a: GET /privacy (default ar) and /terms (en)"
curl -s "$B/privacy" | python3 -c "import sys,json; d=json.load(sys.stdin); print('privacy lang:', d['lang'], '| title:', d['title'], '| body chars:', len(d['body']))"
curl -s "$B/terms?lang=en" | python3 -c "import sys,json; d=json.load(sys.stdin); print('terms lang:', d['lang'], '| title:', d['title'], '| body chars:', len(d['body']))"
curl -s "$B/privacy?lang=fr" | python3 -c "import sys,json; d=json.load(sys.stdin); print('privacy fr title:', d['title'])"

HDR "TEST 6b: GET /admin/stats as admin (and 403 as rider)"
curl -s -w '\nHTTP %{http_code}\n' $B/admin/stats -H "Authorization: Bearer $ADMIN" | python3 -c "import sys,json; d=json.load(sys.stdin); print('stats:', d)"
curl -s -o /dev/null -w 'rider -> admin/stats HTTP %{http_code}\n' $B/admin/stats -H "Authorization: Bearer $SAMIRA"

HDR "EXTRA: estimate, parcel tracking (seed), sync queue, admin config"
curl -s -X POST $B/rides/estimate -H "Authorization: Bearer $SAMIRA" -H 'Content-Type: application/json' -d '{"pickup":{"address_text":"Hay Hydra, Algiers","latitude":36.745,"longitude":3.05},"dropoff":{"address_text":"Grande Poste, Algiers","latitude":36.771,"longitude":3.059}}' | python3 -c "import sys,json; d=json.load(sys.stdin); print('estimate:', d['estimates'])"
SEED_PARCEL=$(python3 -c "import sqlite3; c=sqlite3.connect('/home/hatch/workspace/kherja-native/backend/server/kherja.db'); print(c.execute(\"SELECT id FROM parcels LIMIT 1\").fetchone()[0])")
curl -s $B/parcels/$SEED_PARCEL/tracking -H "Authorization: Bearer $SAMIRA" | python3 -c "import sys,json; d=json.load(sys.stdin); print('seed parcel stages:', [e['stage'] for e in d['events']], 'current:', d['current_stage'])"
curl -s -X POST $B/sync/queue -H "Authorization: Bearer $SAMIRA" -H 'Content-Type: application/json' -d '{"operations":[{"client_mutation_id":"22222222-3333-4444-5555-666666666666","method":"POST","path":"/support/tickets","body":{"subject":"Sync test","category":"other","message":"queued offline ticket"},"queued_at":"2026-11-29T17:00:00Z"}]}' | python3 -c "import sys,json; d=json.load(sys.stdin); print('sync result:', d['results'])"
curl -s $B/admin/config -H "Authorization: Bearer $ADMIN" | python3 -c "import sys,json; d=json.load(sys.stdin); print('config:', d['base_fare_car_dzd'], d['per_km_car_dzd'], d['base_fare_motorcycle_dzd'], d['commission_rate'])"
echo "ALL TESTS DONE"
