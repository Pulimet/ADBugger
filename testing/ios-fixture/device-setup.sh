#!/usr/bin/env bash
# Builds the fixture app dev-signed for a real iPhone and installs it with devicectl.
# Usage: testing/ios-fixture/device-setup.sh <device-udid> <team-id> [bundle-id]
# The bundle id must be unique to your team (free accounts cannot reuse com.example ids), default com.<team>.adbugger.fixture.
set -euo pipefail

UDID="${1:?device udid}"
TEAM="${2:?team id}"
BUNDLE="${3:-com.$(echo "$TEAM" | tr 'A-Z' 'a-z').adbugger.fixture}"
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="${IOS_E2E_OUT:-$HERE/../../build/ios-e2e}/device-fixture"

rm -rf "$OUT"
mkdir -p "$OUT/ADBFixture.xcodeproj"
cp "$HERE/FixtureApp.swift" "$OUT/"
sed "s#com.example.adbugger.fixture#$BUNDLE#g" "$HERE/Info.plist" > "$OUT/Info.plist"
sed -e "s#__TEAM__#$TEAM#" -e "s#__BUNDLE_ID__#$BUNDLE#" "$HERE/ADBFixture.pbxproj.template" > "$OUT/ADBFixture.xcodeproj/project.pbxproj"

(cd "$OUT" && xcodebuild build -project ADBFixture.xcodeproj -target ADBFixture -configuration Debug \
  -destination "id=$UDID" -allowProvisioningUpdates SYMROOT="$OUT/build" >"$OUT/build.log" 2>&1) || { tail -30 "$OUT/build.log"; exit 1; }
APP="$OUT/build/Debug-iphoneos/ADBFixture.app"
xcrun devicectl device install app --device "$UDID" "$APP"
echo "$BUNDLE"
