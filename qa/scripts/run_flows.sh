#!/usr/bin/env bash
# Runs every Maestro flow against the emulator that is already booted, the QA backend that is already running, and the APKs
# in $QA_APKS (passenger + driver debug builds). Never stops at the first failure: each flow writes its own exit code, junit file,
# screenshots, logcat and (for failures) video under $QA_OUT, and the report step turns that into PASS/FAIL.
#   QA_FLOWS="02_login_tester_home 05_ride_request_cancel"   run only these (default: all)
set -uo pipefail
cd "$(dirname "$0")/../.."
OUT="${QA_OUT:-qa/report}"; APKS="${QA_APKS:-apks}"
mkdir -p "$OUT"/{junit,shots,logs,status,video}
python3 qa/scripts/gen_strings.py || echo "strings generator reported missing keys (see above); the run continues" >&2

P_APK=$(find "$APKS" -name '*passenger*debug*.apk' | head -1); D_APK=$(find "$APKS" -name '*driver*debug*.apk' | head -1)
[ -n "$P_APK" ] && [ -n "$D_APK" ] || { echo "APKs not found under $APKS" >&2; exit 2; }
# The REAL backend, with a throw-away database, on :8080 (the emulator reaches it as 10.0.2.2:8080).
export QA_WORK="$OUT/backend"; export TESTER_OTP="${TESTER_OTP:-2468}"
qa/scripts/start_backend.sh > "$OUT/logs/backend_start.log" 2>&1 || { cat "$OUT/logs/backend_start.log"; exit 2; }
trap 'kill "$(cat "$QA_WORK/server.pid" 2>/dev/null)" 2>/dev/null || true' EXIT
adb wait-for-device
adb install -r -g "$P_APK" > "$OUT/logs/install_passenger.log" 2>&1 || { cat "$OUT/logs/install_passenger.log"; exit 2; }
adb install -r -g "$D_APK" > "$OUT/logs/install_driver.log" 2>&1 || { cat "$OUT/logs/install_driver.log"; exit 2; }
adb shell pm list packages | grep -E "dz\.bubu\.(passenger|driver)" > "$OUT/logs/installed_packages.txt" || true
adb emu geo fix 3.0588 36.7538 > /dev/null 2>&1 || true   # mock GPS: Algiers (longitude first)

PHONE="${QA_PHONE:-0555010001}"      # seeded FICTIONAL tester passenger (+213555010001)
OTP="${TESTER_OTP:-2468}"            # TESTER_OTP of the local QA backend (never a real code)
NEW_PHONE="${QA_NEW_PHONE:-0551234567}"; DEMO_CODE=1234   # DEMO_OTP of the local QA backend

run_flow() {  # name locale [actor-mode]
  local name="$1" locale="$2" actor="${3:-}" tag="${1}_${2}" actor_pid=""
  local envfile="qa/maestro/.generated/env_${locale}.txt"
  local -a args=(); mapfile -t lines < "$envfile"
  for l in "${lines[@]}"; do [ -n "$l" ] && args+=(-e "$l"); done
  adb logcat -c || true
  local video="/sdcard/${tag}.mp4"; adb shell screenrecord --time-limit 170 "$video" > /dev/null 2>&1 & local rec=$!
  if [ -n "$actor" ]; then
    MODE="$actor" TIMEOUT_S=200 RESULT_FILE="$OUT/status/${tag}.actor.json" node qa/scripts/driver_actor.js > "$OUT/logs/${tag}.actor.log" 2>&1 & actor_pid=$!
  fi
  maestro test --format junit --output "$OUT/junit/${tag}.xml" --test-output-dir "$OUT/shots/${tag}" \
    -e SHOT_PREFIX="$tag" -e PHONE="$PHONE" -e OTP="$OTP" -e NEW_PHONE="$NEW_PHONE" -e DEMO_CODE="$DEMO_CODE" \
    "${args[@]}" "qa/maestro/flows/${name}.yaml" > "$OUT/logs/${tag}.maestro.log" 2>&1
  local code=$?; echo "$code" > "$OUT/status/${tag}.exit"
  [ -n "$actor_pid" ] && { kill "$actor_pid" 2>/dev/null || true; wait "$actor_pid" 2>/dev/null || true; }
  kill -INT "$rec" 2>/dev/null || true; sleep 2
  adb logcat -d -v time > "$OUT/logs/${tag}.logcat.txt" 2>&1 || true
  if [ "$code" -ne 0 ]; then adb pull "$video" "$OUT/video/${tag}.mp4" > /dev/null 2>&1 || true; fi
  adb shell rm -f "$video" > /dev/null 2>&1 || true
  # Every screenshot Maestro took is also copied flat into visual/current for the visual-regression comparison.
  mkdir -p qa/visual/current; find "$OUT/shots/${tag}" -name '*.png' -exec cp {} qa/visual/current/ \; 2>/dev/null || true
  echo "[$([ "$code" -eq 0 ] && echo PASS || echo FAIL)] ${tag}"
}

want() { [ -z "${QA_FLOWS:-}" ] || [[ " ${QA_FLOWS} " == *" $1 "* ]]; }
want 01_launch_language        && run_flow 01_launch_language en
want 02_login_tester_home      && run_flow 02_login_tester_home en
want 03_register_new_user      && run_flow 03_register_new_user en
want 04_destination_selection  && run_flow 04_destination_selection en
want 05_ride_request_cancel    && run_flow 05_ride_request_cancel en
want 06_negotiation_counter_offer && run_flow 06_negotiation_counter_offer en counter
want 07_driver_accepts_request && run_flow 07_driver_accepts_request en accept
want 08_locale_smoke           && { run_flow 08_locale_smoke en; run_flow 08_locale_smoke fr; run_flow 08_locale_smoke ar; }
want 09_driver_app_launch      && run_flow 09_driver_app_launch en
exit 0   # failures are recorded per flow; the report step decides the job result
