#!/usr/bin/env bash
# Writes the Homebrew cask for ADBugger.
# Usage: scripts/update-cask.sh <version> <dmg-path> <output-file>
set -euo pipefail

version="$1"
dmg="$2"
out="$3"
sha=$(shasum -a 256 "$dmg" | awk '{print $1}')

mkdir -p "$(dirname "$out")"
cat > "$out" <<EOF
cask "adbugger" do
  version "${version}"
  sha256 "${sha}"

  url "https://github.com/Pulimet/ADBugger/releases/download/v#{version}/ADBugger-#{version}.dmg"
  name "ADBugger"
  desc "Debugging tool for Android developers using real devices and emulators"
  homepage "https://pulimet.github.io/ADBugger/"

  depends_on cask: "android-platform-tools"

  app "ADBugger.app"

  # The app is not notarized yet, so clear the quarantine flag to let it launch
  postflight do
    system_command "/usr/bin/xattr",
                   args: ["-dr", "com.apple.quarantine", "#{appdir}/ADBugger.app"]
  end

  zap trash: [
    "~/Library/Preferences/net.alexandroid.adbugger.plist",
    "~/Library/Application Support/ADBugger",
  ]
end
EOF
