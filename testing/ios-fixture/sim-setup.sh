#!/usr/bin/env bash
# Creates (or reuses) the dedicated "ADBugger E2E" simulator, boots it and opens Simulator.app.
# Prints the UDID. Usage: testing/ios-fixture/sim-setup.sh
# Env: IOS_E2E_RUNTIME (runtime id, default: latest stable iOS), IOS_E2E_DEVICE_TYPE (default: iPhone 17 Pro)
set -euo pipefail

NAME="ADBugger E2E"
UDID=$(xcrun simctl list devices -j | python3 -c "
import json,sys
for rt,ds in json.load(sys.stdin)['devices'].items():
    for d in ds:
        if d['name']=='$NAME': print(d['udid']); sys.exit()
")
if [[ -z "$UDID" ]]; then
  RUNTIME="${IOS_E2E_RUNTIME:-$(xcrun simctl list runtimes -j | python3 -c "
import json,sys
rts=[r for r in json.load(sys.stdin)['runtimes'] if r['platform']=='iOS' and r['isAvailable'] and 'beta' not in r.get('buildversion','').lower()]
rts.sort(key=lambda r:[int(x) for x in r['version'].split('.')])
print(rts[-1]['identifier'])
")}"
  TYPE="${IOS_E2E_DEVICE_TYPE:-com.apple.CoreSimulator.SimDeviceType.iPhone-17-Pro}"
  UDID=$(xcrun simctl create "$NAME" "$TYPE" "$RUNTIME")
fi
xcrun simctl bootstatus "$UDID" -b >/dev/null
open -a Simulator --args -CurrentDeviceUDID "$UDID" >/dev/null 2>&1 || echo "Simulator.app not available in the selected Xcode; continuing headless" >&2
echo "$UDID"
