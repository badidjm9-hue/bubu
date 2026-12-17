#!/usr/bin/env bash
# Compiles and runs the pure-logic tests on Linux (swiftc only; no Xcode). Run from anywhere.
# Builds twice: passenger flavor (no flag) and driver flavor (-D APP_DRIVER).
set -euo pipefail
# Linux dev VM: /opt/swift; macOS (Bitrise / a Mac): the toolchain's swiftc.
if [ -z "${SWIFTC:-}" ]; then
  if [ -x /opt/swift/usr/bin/swiftc ]; then SWIFTC=/opt/swift/usr/bin/swiftc; else SWIFTC="$(command -v swiftc || xcrun -f swiftc)"; fi
fi
IOS="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${TMPDIR:-/tmp}/bubu-linuxtests"
mkdir -p "$OUT"
SRC=(
  "$IOS/KHERJA/Mesh/MeshEnvelope.swift"
  "$IOS/KHERJA/Mesh/MeshSHA256.swift"
  "$IOS/KHERJA/Mesh/MeshRelayLogic.swift"
  "$IOS/KHERJA/Security/OfflineDeliveryConfirmation.swift"
  "$IOS/KHERJA/Models/BubuV3.swift"
  "$IOS/KHERJA/Safety/SOSModels.swift"
  "$IOS/KHERJA/App/AppFlavor.swift"
  "$IOS/KHERJA/Services/DeepLink.swift"
  "$IOS/KHERJA/AI/AIModels.swift"
  "$IOS/KHERJA/AI/AILogic.swift"
  "$IOS/KHERJA/AI/AISchedLogic.swift"
  "$IOS/KHERJA/Models/CommissionPaymentV2.swift"
  "$IOS/KHERJA/Services/CommissionPaymentLogic.swift"
  "$IOS/KHERJA/Services/CommissionDraftStore.swift"
  "$IOS/KHERJA/Models/WalletV3.swift"
  "$IOS/KHERJA/Services/DriverPagesLogic.swift"
  "$IOS/LinuxTests/AITests.swift"
  "$IOS/LinuxTests/CommissionTests.swift"
  "$IOS/LinuxTests/DriverPagesTests.swift"
  "$IOS/LinuxTests/main.swift"
)
for f in "${SRC[@]}"; do
  if grep -qE '^import (UIKit|SwiftUI|CryptoKit|CoreBluetooth|SwiftData)' "$f"; then
    echo "NOT PURE: $f"; exit 2
  fi
done
"$SWIFTC" -swift-version 5 -O "${SRC[@]}" -o "$OUT/passenger"
"$SWIFTC" -swift-version 5 -O -D APP_DRIVER "${SRC[@]}" -o "$OUT/driver"
echo "== passenger flavor =="; "$OUT/passenger"
echo "== driver flavor =="; "$OUT/driver"
