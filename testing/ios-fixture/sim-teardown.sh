#!/usr/bin/env bash
# Shuts down and deletes the dedicated "ADBugger E2E" simulator.
set -euo pipefail

NAME="ADBugger E2E"
xcrun simctl list devices -j | python3 -c "
import json,sys
for rt,ds in json.load(sys.stdin)['devices'].items():
    for d in ds:
        if d['name']=='$NAME': print(d['udid'])
" | while read -r UDID; do
  xcrun simctl shutdown "$UDID" 2>/dev/null || true
  xcrun simctl delete "$UDID"
  echo "deleted $UDID"
done
