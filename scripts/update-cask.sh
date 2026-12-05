#!/usr/bin/env bash
# Writes the Homebrew cask for ADBugger.
# Usage: scripts/update-cask.sh <version> <arm64-dmg-path> <x64-dmg-path> <output-file>
set -euo pipefail

version="$1"
sha_arm=$(shasum -a 256 "$2" | awk '{print $1}')
sha_intel=$(shasum -a 256 "$3" | awk '{print $1}')
out="$4"

mkdir -p "$(dirname "$out")"
cat > "$out" <<EOF
cask "adbugger" do
  version "${version}"

  on_arm do
    sha256 "${sha_arm}"
    url "https://github.com/Pulimet/ADBugger/releases/download/v#{version}/ADBugger-#{version}-arm64.dmg"
  end
  on_intel do
    sha256 "${sha_intel}"
    url "https://github.com/Pulimet/ADBugger/releases/download/v#{version}/ADBugger-#{version}-x64.dmg"
  end

  name "ADBugger"
  desc "Debugging tool for Android developers using real devices and emulators"
  homepage "https://pulimet.github.io/ADBugger/"

  depends_on cask: "android-platform-tools"

  app "ADBugger.app"

  # The app is not notarized yet, so clear the quarantine flag to let it launch
  postflight_steps do
    run "/usr/bin/xattr", args: ["-dr", "com.apple.quarantine", "{{appdir}}/ADBugger.app"]
  end

  zap trash: [
    "~/Library/Preferences/net.alexandroid.adbugger.plist",
    "~/Library/Application Support/ADBugger",
  ]
end
EOF
