# ADBugger Development Plan

Step by step plan for new features, macro improvements and global shortcuts. Phases are ordered by priority and dependency. Each step follows the existing flow: command builder in `terminal/commands`, logic in `store/AppStore.kt`, UI in `ui/sections`, strings in `composeResources/values`, tests in `src/test/kotlin`, and docs in `FEATURES.md` and `CHANGELOG.md`.

Status: ✅ done. Steps without a mark are not started.

Conventions for every step:

- Use theme tokens (`MyColors`, `Dimensions`, `Motion`) and existing widgets, no hardcoded colors.
- Add focused unit tests for new models, encoders and command builders.
- Run `./gradlew test` and `./gradlew run` before merging; update screenshots with placeholder data only.

---

## Phase 1: Macro multi-device fixes (bugs in existing behavior)

Current state: `playMacro` runs each step through `CommandLauncher.runAdbShell`, which loops over serials one by one.

1. ✅ **Resolve targets once per run**
   - In `AppStore.playMacro`, resolve serials at start: `selectedTargetsList.ifEmpty { devicesInfo().map { it.serial } }`.
   - Avoids one `adb devices` call per step when no target is selected.
2. ✅ **Run steps in parallel across devices**
   - Add `Terminal.runShellParallel(serials, command)` using `coroutineScope { serials.map { async { runAdbShellCommand(it, command) } }.awaitAll() }`.
   - Keeps recorded timing consistent on all devices.
3. ✅ **Per-device playback mode (optional setting)**
   - Option "Independent timelines": launch one coroutine per device that replays the full step list, so a slow device does not delay others.
4. ✅ **Fix CLI export with no selection**
   - `MacroCli.oneLiner` with empty serials should emit a loop over `adb devices` instead of plain `adb shell`, which fails with more than one device.
   - Example: `for s in $(adb devices | awk 'NR>1 && $2=="device"{print $1}'); do adb -s $s shell ...; done`.
   - Update `MacroTest`.
5. ✅ **Per-device results and error handling**
   - New model `MacroRunResult(serial, status, failedStepIndex, durationMs, lastOutput)`.
   - Detect disconnected devices and non-zero exit; show a results table on the Macros page.
   - Setting: "Stop on first error" or "Continue".
6. ✅ **Resolution independent taps and swipes**
   - New step types `MacroStep.Tap(xPct, yPct)` and `MacroStep.Swipe(x1Pct, y1Pct, x2Pct, y2Pct, ms)`, encoded as `tap:` and `swipe:`.
   - Record from the phone card and tap panel as fractions of screen size.
   - At playback, read `wm size` per device (cache per run) and convert to pixels.
   - Keep `cmd:input tap x y` for backward compatibility; bump file header to `# ADBugger macros v2` and keep decoding v1.

## Phase 2: Macro capabilities

7. ✅ **More step types**
   - `adb:` host commands (install, reverse, push), `local:` commands, `launchApp`, `stopApp`, `screenshot`.
   - Update `MacroStep.encode/decode`, `MacroCli`, editor dropdown for step type.
8. ✅ **Variables**
   - Placeholders `${package}`, `${serial}`, `${text:Label}`.
   - Resolve `${package}` from selected package, `${serial}` per device; prompt once for `${text:...}` before the run.
9. ✅ **Wait conditions**
   - `waitActivity:<component>` (poll `dumpsys activity activities`), `waitLog:<regex>` (logcat stream), `waitUi:<text or resource-id>` (`uiautomator dump`).
   - Timeout per step, default 10 seconds.
10. ✅ **Assertions**
    - `assertUi:`, `assertLogAbsent:<regex>`, `assertActivity:`.
    - Failures mark the device result as failed; turns macros into lightweight UI tests.
11. ✅ **Control flow and speed**
    - Repeat count, loop until stopped, speed multiplier (0.5x, 1x, 2x) applied to delays.
12. ✅ **Macro composition**
    - `macro:<name>` step calls another saved macro; detect cycles before running.
13. ✅ **Record from the physical device**
    - Capture touches with `adb shell getevent -lt`, convert to tap and swipe steps using the input device range from `getevent -p`.
14. ✅ **Macro shortcuts and tray entry**
    - Add optional `Shortcut` to `Macro` (stored in `MacroStore`), list macros in the tray menu. Depends on Phase 3 step 15.
    - Done on the existing `GlobalHotkeys` before step 15; move macro shortcuts to the generalized registry there.

## Phase 3: Global shortcuts for more features

15. ✅ **Generalize the hotkey registry**
    - New sealed type `ShortcutAction { CustomButton(name), Macro(name), BuiltIn(id) }`.
    - New `ShortcutStore` mapping `Shortcut` to `ShortcutAction`; one clash check across all actions.
    - `GlobalHotkeys` dispatches to `AppStore.runShortcutAction`.
16. ✅ **Built-in actions catalog** (`BuiltInAction` enum, each mapped to an existing `AppStore` method)
    - Play or stop macro, toggle macro recording.
    - Screenshot, start or stop screen recording.
    - Restart selected app, clear data and restart.
    - Back, Home, Recents, Power.
    - Open deep link from clipboard, type clipboard text on device.
    - Toggle dark mode, rotation, airplane mode.
    - Switch to next device profile (Phase 4 step 27, not done yet: add it to `BuiltInAction` when that step lands), bug report bundle (step 19, done).
    - Show or hide the app window.
17. ✅ **Shortcuts settings page**
    - Table of actions with an editable shortcut field (reuse `Shortcut.parse`), conflict warnings, reset (no shortcut is set by default, so reset clears all), export and import.
18. ✅ **Notifications for background triggers**
    - Show a tray notification when a shortcut fires while the app is hidden (success or error).

## Phase 4: New features

19. ✅ **Bug report bundle**
    - One action: screenshot, last N logcat lines, `getprop`, app version (`dumpsys package`), optional recording, zipped to Desktop.
20. ✅ **Screenshot gallery**
    - Store captures in an app folder, thumbnail grid, copy to clipboard, open folder, simple annotation (rectangle and arrow).
21. ✅ **Device info dashboard**
    - Card on Targets page: model, Android version, resolution, density, battery, storage, IP.
22. ✅ **Developer options toggles**
    - Show taps, pointer location, layout bounds, GPU overdraw, animation scales, Don't keep activities. Add to Misc page via `SettingsCommands`.
23. ✅ **Network simulation**
    - Emulator `network speed/delay` via console, toggle mobile data and Wi-Fi (`svc data/wifi`), HTTP proxy (`settings put global http_proxy`).
24. ✅ **Locale, time and battery simulation**
    - Change locale, timezone and date; `dumpsys battery set level/unplug/reset`.
25. ✅ **Logcat crash detector**
    - Watch for `FATAL EXCEPTION` and `ANR in`; highlight in Logcat, tray notification, copy stack trace.
26. ✅ **Intent builder**
    - Full `am start` and `am broadcast` editor: action, data, category, flags, extras; save intents like deep links.
27. **Device profiles**
    - Save named target groups, quick switch from top bar and shortcut.
28. **File explorer**
    - Browse with `ls -la`, pull, push, delete, `run-as <package>` for app sandbox.
29. **App data tools**
    - View SharedPreferences XML, pull databases, backup and restore app data.
30. **Performance monitor**
    - Poll `dumpsys cpuinfo`, `meminfo <package>`, `gfxinfo <package>` and battery; live line charts and CSV export.
31. **Command palette**
    - Ctrl/Cmd+K overlay to search pages, built-in actions, macros and custom buttons; reuses the action catalog from step 16.
32. **Live screen mirror**
    - Launch `scrcpy` when installed (check in Settings); later evaluate an in-app mirror with click to tap.

## Phase 5: Release

33. Update `FEATURES.md`, `README.md`, `CHANGELOG.md` and screenshots per phase.
34. Release after each phase (version bump, `release.yml`).

## Dependencies

```mermaid
graph TD
  P1[Phase 1: Macro multi-device fixes] --> P2[Phase 2: Macro capabilities]
  P3a[15: Hotkey registry] --> P2m[14: Macro shortcuts]
  P3a --> P3b[16-18: Built-in actions and Shortcuts page]
  P3b --> P31[31: Command palette]
  P27[27: Device profiles] --> P3b
  P19[19: Bug report bundle] --> P3b
  P2 --> P5[Phase 5: Release]
  P3b --> P5
```
