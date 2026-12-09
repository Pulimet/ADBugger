#!/usr/bin/env bash
# Builds the fixture app for the iOS Simulator into build/ios-e2e/ADBFixture.app (no Xcode project needed).
# Usage: testing/ios-fixture/build.sh
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="${IOS_E2E_OUT:-$HERE/../../build/ios-e2e}"
APP="$OUT/ADBFixture.app"
ARCH="${IOS_FIXTURE_ARCH:-arm64}"

rm -rf "$APP"
mkdir -p "$APP"
xcrun -sdk iphonesimulator swiftc -parse-as-library -O \
  -target "$ARCH-apple-ios17.0-simulator" \
  "$HERE/FixtureApp.swift" -o "$APP/Fixture"
cp "$HERE/Info.plist" "$APP/Info.plist"
codesign --force --sign - "$APP"
echo "$APP"
