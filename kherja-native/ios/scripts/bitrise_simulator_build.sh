#!/bin/bash
# Unsigned Debug build of one BUBU iOS scheme for the iOS Simulator (used by the Bitrise workflows; also runnable on any Mac).
# Usage: bash ios/scripts/bitrise_simulator_build.sh "BUBU"   |   bash ios/scripts/bitrise_simulator_build.sh "BUBU Driver"
# Writes the full log, an errors-only digest and (on success) the .app into $BITRISE_DEPLOY_DIR (default ./build-output).
set -uo pipefail
SCHEME="${1:?scheme name required (BUBU or BUBU Driver)}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"          # .../kherja-native/ios
OUT="${BITRISE_DEPLOY_DIR:-$HERE/build-output}"
mkdir -p "$OUT"
SAFE="$(echo "$SCHEME" | tr ' ' '_')"
DERIVED="${BITRISE_SOURCE_DIR:-$HERE}/.derived-$SAFE"
cd "$HERE" || exit 1
xcodebuild -version
xcodebuild -project KHERJA.xcodeproj -scheme "$SCHEME" -configuration Debug -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO build 2>&1 | tee "$OUT/build-$SAFE.log"
RC=${PIPESTATUS[0]}
# Distinct compiler/project errors: the first thing to read when the build fails.
grep -E "error:" "$OUT/build-$SAFE.log" | sort -u | head -150 > "$OUT/errors-$SAFE.txt" || true
echo "[bitrise_simulator_build] scheme=$SCHEME exit=$RC distinct_error_lines=$(wc -l < "$OUT/errors-$SAFE.txt" | tr -d ' ')"
if [ "$RC" -eq 0 ]; then
  APP="$(find "$DERIVED/Build/Products/Debug-iphonesimulator" -maxdepth 1 -name '*.app' | head -1)"
  if [ -n "$APP" ]; then ditto "$APP" "$OUT/$SAFE-Simulator.app" && echo "SIMULATOR_BUILD_SUCCESS: $APP"; fi
fi
exit "$RC"
