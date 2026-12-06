#!/usr/bin/env bash
# BUBU real-device smoke helper (Android phone over USB or wireless adb). Automates: device facts, install, launch, log capture,
# crash/ANR detection, frame-time (jank) snapshot, screenshot, optional screen recording / bugreport.
# It does NOT drive the UI (login, booking, SOS...): that is the human checklist in design/status/android_device_test_plan.md.
# NOT RUN in the authoring sandbox (no device, no adb): syntax-checked only (bash -n). First real use = the owner's phone.
#
#   design/tools/android_device_smoke.sh --passenger app-passenger-debug.apk --driver app-driver-debug.apk [options]
# Options:
#   -s, --serial SERIAL     adb device serial (required when more than one device is attached)
#   --passenger FILE.apk    passenger APK (package dz.bubu.passenger)        --driver FILE.apk   driver APK (dz.bubu.driver)
#   --out DIR               output folder (default ./device-smoke-<timestamp>)
#   --no-install            skip install, use what is already on the phone
#   --clear                 clear app data before launch (fresh-install behaviour, loses login)
#   --grant                 install with -g (grant all runtime permissions). Default is OFF so the permission prompts can be tested
#   --seconds N             seconds to observe each app after launch (default 20)
#   --interactive           after launch reset the frame stats and WAIT for you to use the app (press Enter), then capture jank
#   --record N              screenrecord N seconds (max 180) per app while observing
#   --bugreport             also capture `adb bugreport` (large, slow)
#   --monkey N              run N random monkey events per app (OFF by default: it may press SOS or other real buttons)
# Exit: 0 = installed, launched, alive, no crash/ANR signature in the log;  1 = install failure, process died, or crash/ANR found;  2 = usage / adb problem.
set -u

PKG_PAX="dz.bubu.passenger"; PKG_DRV="dz.bubu.driver"
SERIAL=""; APK_PAX=""; APK_DRV=""; OUT=""; DO_INSTALL=1; CLEAR=0; GRANT=0; SECS=20; INTERACTIVE=0; RECORD=0; BUGREPORT=0; MONKEY=0

usage() { sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
while [ $# -gt 0 ]; do
  case "$1" in
    -s|--serial) SERIAL="${2:-}"; shift 2 ;;
    --passenger) APK_PAX="${2:-}"; shift 2 ;;
    --driver) APK_DRV="${2:-}"; shift 2 ;;
    --out) OUT="${2:-}"; shift 2 ;;
    --no-install) DO_INSTALL=0; shift ;;
    --clear) CLEAR=1; shift ;;
    --grant) GRANT=1; shift ;;
    --seconds) SECS="${2:-20}"; shift 2 ;;
    --interactive) INTERACTIVE=1; shift ;;
    --record) RECORD="${2:-0}"; shift 2 ;;
    --bugreport) BUGREPORT=1; shift ;;
    --monkey) MONKEY="${2:-0}"; shift 2 ;;
    -h|--help) usage ;;
    *) echo "unknown option: $1" >&2; usage ;;
  esac
done
[ -n "$APK_PAX" ] || [ -n "$APK_DRV" ] || [ "$DO_INSTALL" -eq 0 ] || { echo "give --passenger and/or --driver (or --no-install)" >&2; usage; }

command -v adb >/dev/null 2>&1 || { echo "adb not found. Install Android platform-tools and put it on PATH." >&2; exit 2; }
ADB=(adb); [ -n "$SERIAL" ] && ADB=(adb -s "$SERIAL")
n_dev=$(adb devices | awk 'NR>1 && $2=="device"{c++} END{print c+0}')
if [ -z "$SERIAL" ] && [ "$n_dev" -ne 1 ]; then echo "expected exactly 1 attached device, found $n_dev (use -s SERIAL). 'adb devices' says:" >&2; adb devices >&2; exit 2; fi
"${ADB[@]}" get-state >/dev/null 2>&1 || { echo "device not reachable (unlock the phone, accept the USB-debugging prompt)" >&2; exit 2; }

[ -n "$OUT" ] || OUT="./device-smoke-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT" || exit 2
SUMMARY="$OUT/summary.txt"; : > "$SUMMARY"
say() { echo "$*" | tee -a "$SUMMARY"; }
sh_() { "${ADB[@]}" shell "$@" | tr -d '\r'; }

API=$(sh_ getprop ro.build.version.sdk)
{
  echo "== device facts"; echo "model: $(sh_ getprop ro.product.model)  brand: $(sh_ getprop ro.product.brand)"
  echo "android: $(sh_ getprop ro.build.version.release) (API $API)  abi: $(sh_ getprop ro.product.cpu.abi)"
  echo "locale: $(sh_ getprop persist.sys.locale) $(sh_ getprop ro.product.locale)  density: $(sh_ wm density | tr '\n' ' ')  size: $(sh_ wm size | tr '\n' ' ')"
  echo "battery: $(sh_ dumpsys battery | grep -E 'level|status' | tr -s ' ' | tr '\n' ';')"
  echo "free storage: $(sh_ df /data | tail -1)"
} | tee -a "$SUMMARY"
if [ "${API:-0}" -lt 26 ]; then say "FAIL: API $API < 26 (minSdk 26). The apps cannot be installed on this phone."; exit 1; fi

RC=0
fail() { say "FAIL: $*"; RC=1; }

install_apk() { # $1 apk $2 pkg
  local apk="$1" pkg="$2" flags=(-r -d)
  [ "$GRANT" -eq 1 ] && flags+=(-g)
  [ -f "$apk" ] || { fail "apk not found: $apk"; return 1; }
  say "-- installing $pkg from $apk"
  local res; res=$("${ADB[@]}" install "${flags[@]}" "$apk" 2>&1 | tr -d '\r' | tail -3)
  echo "$res" >> "$SUMMARY"
  echo "$res" | grep -q "Success" || { fail "install of $pkg failed: $(echo "$res" | tail -1)"; return 1; }
  say "   installed: $(sh_ dumpsys package "$pkg" | grep -m1 versionName | tr -d ' ')"
}

observe() { # $1 pkg
  local pkg="$1"; local tag="${pkg##*.}"; local log="$OUT/logcat-$tag.txt"
  say ""; say "== $pkg"
  if ! sh_ pm list packages "$pkg" | grep -q "package:$pkg$"; then fail "$pkg is not installed"; return; fi
  [ "$CLEAR" -eq 1 ] && { sh_ pm clear "$pkg" >/dev/null; say "   app data cleared"; }
  "${ADB[@]}" logcat -c
  "${ADB[@]}" logcat -v threadtime > "$log" 2>&1 &
  local lpid=$!
  sh_ am force-stop "$pkg" >/dev/null
  sh_ dumpsys gfxinfo "$pkg" reset >/dev/null 2>&1
  local t0; t0=$(date +%s)
  sh_ monkey -p "$pkg" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 4
  local pid; pid=$(sh_ pidof "$pkg" | awk '{print $1}')
  if [ -n "$pid" ]; then say "   launched, pid $pid, ${SECS}s observation"; else fail "$pkg did not start (no process after 4 s)"; fi
  say "   cold-start (am start -W): $("${ADB[@]}" shell am start -W -n "$pkg/dz.kherja.app.MainActivity" 2>/dev/null | tr -d '\r' | grep -E 'TotalTime|WaitTime' | tr '\n' ' ')"
  [ "$RECORD" -gt 0 ] && { "${ADB[@]}" shell screenrecord --time-limit "$((RECORD>180?180:RECORD))" "/sdcard/bubu-$tag.mp4" >/dev/null 2>&1 & }
  if [ "$INTERACTIVE" -eq 1 ]; then
    sh_ dumpsys gfxinfo "$pkg" reset >/dev/null 2>&1
    read -r -p "   Use the $tag app now (scroll lists, open sheets, switch tabs, animate). Press Enter when done... " _ || true
  else
    for _ in 1 2 3 4 5 6; do sh_ input swipe 540 1600 540 600 350; sleep 1; sh_ input swipe 540 600 540 1600 350; sleep 1; done
    [ "$SECS" -gt 12 ] && sleep "$((SECS-12))"
  fi
  if [ "$MONKEY" -gt 0 ]; then say "   monkey: $MONKEY events (seed 42, throttle 300 ms)"; sh_ monkey -p "$pkg" --throttle 300 -s 42 --pct-syskeys 0 --ignore-crashes --ignore-timeouts "$MONKEY" >"$OUT/monkey-$tag.txt" 2>&1; fi
  pid=$(sh_ pidof "$pkg" | awk '{print $1}')
  if [ -n "$pid" ]; then say "   still alive after observation (pid $pid)"; else fail "$pkg process is gone after observation (crash or killed)"; fi
  # frame stats
  sh_ dumpsys gfxinfo "$pkg" > "$OUT/gfxinfo-$tag.txt" 2>&1
  say "   frames: $(grep -E 'Total frames rendered|Janky frames' "$OUT/gfxinfo-$tag.txt" | tr -s ' ' | tr '\n' ';')"
  say "   percentiles: $(grep -E '^(50|90|95|99)th percentile' "$OUT/gfxinfo-$tag.txt" | tr '\n' ';')"
  say "   (read jank only if you exercised the app; the idle intro screen proves nothing. Targets: janky < 5 %, 90th <= 16 ms, 99th <= 32 ms)"
  "${ADB[@]}" exec-out screencap -p > "$OUT/screen-$tag.png" 2>/dev/null && say "   screenshot: $OUT/screen-$tag.png"
  [ "$RECORD" -gt 0 ] && { sleep 2; "${ADB[@]}" pull "/sdcard/bubu-$tag.mp4" "$OUT/" >/dev/null 2>&1 && say "   recording: $OUT/bubu-$tag.mp4"; }
  kill "$lpid" 2>/dev/null; wait "$lpid" 2>/dev/null
  # crash / ANR signatures for this package
  local crash; crash=$(grep -E "FATAL EXCEPTION|ANR in $pkg|Process: $pkg|Force finishing activity $pkg|has died: .*$pkg|AndroidRuntime: .*$pkg|am_crash.*$pkg|am_anr.*$pkg" "$log" | head -5)
  if [ -n "$crash" ]; then fail "$pkg crash/ANR signature in $log:"; echo "$crash" | sed 's/^/     /' | tee -a "$SUMMARY"; else say "   no crash/ANR signature in logcat ($log, $(wc -l < "$log") lines)"; fi
  # app's own warnings worth a human look
  local warn; warn=$(grep -cE " (W|E) .*($pkg|dz\.kherja)" "$log"); say "   warning/error lines mentioning the app: $warn (grep them in the log)"
  say "   elapsed: $(( $(date +%s) - t0 )) s"
}

if [ "$DO_INSTALL" -eq 1 ]; then
  [ -n "$APK_PAX" ] && install_apk "$APK_PAX" "$PKG_PAX"
  [ -n "$APK_DRV" ] && install_apk "$APK_DRV" "$PKG_DRV"
fi
[ -n "$APK_PAX" ] || [ "$DO_INSTALL" -eq 0 ] && observe "$PKG_PAX"
[ -n "$APK_DRV" ] || [ "$DO_INSTALL" -eq 0 ] && observe "$PKG_DRV"

if [ "$BUGREPORT" -eq 1 ]; then say ""; say "-- capturing bugreport (slow)..."; if "${ADB[@]}" bugreport "$OUT/bugreport" >/dev/null 2>&1; then say "   $OUT/bugreport*.zip"; else say "   bugreport failed"; fi; fi
say ""; say "== result: $([ "$RC" -eq 0 ] && echo 'PASS (automated part only)' || echo 'FAIL')   output: $OUT"
say "The automated part proves install + launch + no crash while observed. It proves NOTHING about login, booking, offline, voice, SOS, notifications: use the checklist."
exit "$RC"
