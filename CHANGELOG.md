# Changelog

## 1.3.1 (2026-12-24)

- Remote input: the Touch pad (Capture and Mirror view) is resizable with a new Size slider, from 1x to 2.5x. The card grows to fit.

## 1.3.0 (2026-12-10)

- iOS mode (macOS only): a segmented `Android | iOS` switch at the top left reuses the same pages for Xcode simulators and real iPhones. Pages: Devices, Simulators (boot, shut down, erase, clone, create, runtime download), Apps (launch, install, uninstall, deep links, app data), Permissions, Remote input, Device info, Device controls, Shell, Macros, Custom buttons, Logs with crash detector, Performance, Screenshots, Files, Ports and Settings. Pages without iOS support are hidden, and unsupported actions are disabled with a tooltip.
- Optional tools are detected in Settings and never bundled: AXe (simulator input), libimobiledevice, pymobiledevice3 and WebDriverAgent (real device input, signed with your Apple ID).
- Macros and deep links are stored per platform.
- Docs: iOS section in FEATURES.md with a WebDriverAgent setup guide, and iOS screenshots on the website.

## 1.2.4 (2026-12-06)

- Fix: the app reported version 1.2.2 and kept offering an update, because the in-app version was not bumped in 1.2.3. A test now checks it matches the packaging version.

## 1.2.3 (2026-12-06)

- Fix: Macro recording now captures Packages page actions (Open, Close, Restart, Clear data, Clear and restart) as launch, stop and `pm clear` steps.
- Fix: "Record device touches" finds the real touchscreen on physical devices (prefers the direct input device) and accepts `getevent` lines that start with a device path.
- Macros: more compact page. The option switches are smaller and share one row with their descriptions on hover. The recorder instructions, saving notes and export notes moved behind small "explain" links with a hover popup, replacing the collapse arrow. New `ExplainLink` widget.
- Macros: the step type dropdown matches the height of the other controls in its row, and the Saved macros card can be hidden or shown with the button in the Recorder header (remembered).

## 1.2.2 (2026-12-05)

- Fix: the packaged 1.2.1 app failed to start (VerifyError in AppStore) because ProGuard rewrote the store interface hierarchy. The store classes are now kept as is.

## 1.2.1 (2026-12-05)

- Volume: sliders use each stream's real range (Read fetches it from the device) instead of a fixed 0-25, so Ring and Alarm no longer fail with out-of-range values.
- Tests: added unit tests for the shell, folder pull, device settings and file explorer logic, the terminal classes, macros, bug reports and preferences. `UpdateChecker.check` takes an injectable fetch function so it can be tested without network.
- Security: importing macros that contain adb or local shell steps now asks for confirmation first. Device serials, activity and component names are validated and quoted before they reach a shell, adb commands without shell syntax run without a shell, and update links open only for trusted GitHub release URLs.
- Local data: settings, macros, buttons and shortcuts are stored in `~/.adbugger/preferences.properties` (owner-only, written atomically) instead of the OS preference store. Existing data is migrated once on first launch. Exports, screenshots and backups use private folders, and backups older than 30 days are removed. Macros are stored as plain text. Macros, buttons and links are no longer limited to 8 KB each.
- Performance: Logcat and ADB logs are capped at 20,000 lines, log lists use stable keys, process output is drained while waiting (no pipe deadlocks), shell output is bounded, and window size and position saves are debounced and clamped to visible screens.
- Reliability: quitting no longer hangs when a device is slow to disconnect, and interrupted commands stop their process. Temp file names on the device are randomized.
- Windows: adb commands without shell syntax run without `cmd /c`.
- Exit: the window stays responsive and shows "Disconnecting devices..." while wireless targets disconnect.
- Logs: Ctrl/Cmd+F focuses the search box of a log panel.
- macOS: removed the unneeded `allow-dyld-environment-variables` entitlement.
- Shortcuts: global shortcut callbacks now run on the UI thread. The Macros page notes that macros are stored as plain text.
- Window: Ctrl+Plus, Ctrl+Minus and Ctrl+0 (Cmd on a Mac) zoom the whole interface between 70% and 160% and reset it. The choice is remembered.
- Performance: log lines are batched (one UI update per 100 ms instead of one per line), state updates are atomic, preference writes are debounced and flushed on exit, the bug report streams its screenshot and recording into the zip, and the shell session starts off the UI thread and closes on exit.
- Exports: logs, bug reports, recordings and pulled files go to the Desktop, or the home folder when there is no Desktop, and an existing file is never overwritten. Saving logs no longer passes the device serial through a shell. Shortcut and macro imports are limited to 1 MB.
- Internal: `AppStore` logic moved into `LogcatController`, `PerfController`, `FolderPullController`, `FileExplorerController`, `ShellController`, `MacroRecorder` and `MacroPlayer`. `Terminal` emulator and device settings commands moved into `EmulatorTerminal` and `DeviceSettingsTerminal`. `Macro.kt` and `MacrosPage.kt` are split by feature.

## 1.2.0 (2026-12-05)

- macOS: releases now ship native DMGs for Apple silicon (`ADBugger-<version>-arm64.dmg`) and Intel (`ADBugger-<version>-x64.dmg`). The app no longer contains Intel code on Apple silicon, so the "Support ending for Intel-based apps" (Rosetta) warning is gone.
- Homebrew: the cask now selects the arm64 or Intel DMG, so `brew upgrade --cask Pulimet/tap/adbugger` keeps working on both.
- Release workflow: builds each macOS architecture on a native runner and verifies the binary architecture before publishing.

## 1.0.13 (2026-12-05)

- Packages: State group with Disable, Enable, Remove (user 0, confirmed) and Restore, plus Block/Unblock Play Store updates. Stop all 3rd party apps, Kill cached processes and a keep list (also in the palette and tray). New Components dialog lists a package's activities, services, receivers and providers with enable, disable, start, broadcast and copy.
- Device controls: new Telephony tab (call, end call, add contact, compose SMS, clear messages and contacts with confirmation), Settings tab (browse and edit `settings` and run `content query`), default apps card (browser, dialer, SMS, home, assistant), mock location card with saved places, screen and power card (stay awake, screen timeout, doze, volume), hotspot and network status card, and car mode with sensor privacy.
- Files: pulling a folder keeps its structure under `~/.adbugger/files/<serial>/`, skips files with the same size and modification minute, shows progress, can be cancelled and ends with a summary.
- Input: text escaping now also covers `$`, `^`, `!`, `#`, `?`, `[` and `]`, live typing and macros share one helper, and a warning is logged for characters `input text` cannot type.
- Devices: after `adb tcpip` a security banner offers Back to USB mode and Disconnect all, Wi-Fi targets are tagged in the list and the status bar, and a "Disconnect Wi-Fi devices when ADBugger closes" switch (off by default) is available.
- Updates: the top bar shows an Update button when a newer GitHub release exists (checked once at launch). Its menu opens the release page and, on macOS, copies the Homebrew command `brew upgrade --cask Pulimet/tap/adbugger`.
- Website: new searchable ADB commands reference page with a "More info" explanation for each command.

## 1.0.12 (2026-12-02)

- Install: ADBugger is now available through Homebrew on macOS with `brew install --cask Pulimet/tap/adbugger`. The release workflow updates the cask automatically, and signing and notarization of the DMG are supported once the Apple credentials are configured.

## 1.0.11 (2026-12-02)

- Macros: the Recorder instructions (steps 1 to 3) can be hidden with the arrow button in the card header. The choice is remembered.
- Navigation: help text that points to another page (for example Remote input in the Macros recorder, or the Devices page when no target is selected) is now a clickable link that opens that page.
- Top bar and tray: the screen recording button is now labelled "Screen rec" with a video icon, so it is not confused with the macro Record button.
- Macros: the recorder steps now name Remote input and On-screen keys, and explain that touches made on the device itself are captured only with "Record device touches".
- Mirror: the button checks that scrcpy is installed before launching. If it is missing, the log explains how to install it or set its folder in Settings.
- Remote input: the Touch pad has Capture and Mirror buttons. Capture shows the device screen inside the pad so you can see what a tap will hit, refreshes after each tap or swipe, and fills in the screen resolution.

## 1.0.10 (2026-12-01)

- Navigation: the sidebar is reorganized into task based sections (Connect, Apps, Device, Interact, Diagnose). Misc is now Device controls, Keyboard is Remote input, and Logcat and ADB Logs share a Logs page with tabs.
- Emulators: improved system image selection and installation.
- Settings: after Check, the resolved scrcpy path is shown.
- Fixed: Koin starts only once, so the app survives recomposition.

- Live screen mirror: a Mirror button in the top bar (and a palette action) opens a scrcpy window for each selected device. Settings has a scrcpy folder and a Check button; an empty folder uses the PATH.
- Command palette: press Ctrl+K (Cmd+K on a Mac) to search every page, built-in action, macro and custom button. Arrow keys move, Enter runs the item, Esc closes.
- Debug: new Performance page. Start a monitor that polls dumpsys cpuinfo, meminfo, gfxinfo and battery every 2 seconds on the first selected device and draws live line charts (CPU, memory, janky frames, battery, temperature) for the last 120 readings. App metrics follow the selected package. Export the samples as CSV.
- Packages: new App Data tab. For the selected debuggable package, list its SharedPreferences files and databases, view preference values, pull a database with its -wal and -shm files, back up the whole data folder as a tar archive and restore it.
- Debug: new Files page. Browse the first selected device (ls -la), open folders, go up, pull files to ~/.adbugger/files, push files into the open folder and delete entries. A switch browses a selected debuggable app's private storage through run-as.
- Targets: device profiles. Save the selected targets as a named profile, apply or delete it on the Select tab, and switch between profiles from the top bar or with the new built-in shortcut action "Switch to the next device profile". Only connected targets of a profile are selected.
- Packages: new Intents tab. Build a full `am start`, `am broadcast` or `am startservice` command (action, data, MIME type, categories, component, flags by name or number, typed extras), see the command live, send it to the selected targets and save intents by title.
- Logcat: crash detector. `FATAL EXCEPTION` and `ANR in <package>` lines are highlighted, the whole stack trace is copied when you copy such a line, and a tray notice names the crashed or unresponsive app.
- Misc: new Locale, time and battery card. Set the language (`system_locales`), time zone and date/time (`cmd alarm`, turning automatic time off, with a button to go back), and simulate the battery level, unplugged state and reset (`dumpsys battery`). Invalid input is checked and only logged.
- Misc: new Network simulation card with mobile data on/off (`svc data`), emulator network speed and latency presets (sent to the emulator console with `adb emu network`, real devices are skipped), and an HTTP proxy field with Apply and Remove.
- Misc: new Developer options card with On/Off buttons for Show taps, Pointer location, Layout bounds, GPU overdraw and Don't keep activities, plus animation scale presets (Off, 0.5x, 1x, 2x, 5x) that set the window, transition and animator scales together.
- Targets: a Device info card under the device list shows the model, Android version and API level, resolution, density, battery, storage and Wi-Fi IP of the first selected device (or the first connected one), with a refresh button.
- Macros: the target devices are resolved once when playback starts (instead of querying `adb devices` before every step), and playback stops with a log message when no device is connected.
- Macros: each step runs on all target devices at the same time, so recorded timing stays the same on every device instead of drifting with each extra device.
- Macros: new "Independent timelines" switch (saved). Each device replays the whole macro at its own pace, so a slow device does not hold back the others.
- Macros: Copy as CLI works with no target selected (it loops over every connected device instead of failing with "more than one device"), and runs each command on several devices in parallel, like the app.
- Macros: a "Last run" list shows each device's result (passed, failed or stopped), the first failing step, the duration and the error output.
- Macros: new "Stop on error" switch (saved). A device that fails a step skips the rest of the macro while the other devices continue.
- Macros: recorded taps and swipes are saved as screen percentages and converted with each device's `wm size` at playback (and in Copy as CLI), so one macro works on phones and tablets with different resolutions. Taps and swipes can be edited as percentages. The export file format is now v2; v1 files still import.
- Macros: new step types next to adb shell commands: host adb commands (`adb -s <serial> ...`, e.g. install or reverse), computer commands (run once on this machine, e.g. a Gradle build), launch app, stop app and screenshot (saved to the Desktop per device). Pick the type in the "Step type" dropdown and add it; Copy as CLI supports all of them.
- Macros: step text can use variables. `${package}` is the selected package, `${serial}` is each device's serial (the step runs once per device) and `${text:Label}` asks for a value in a dialog before each run. Copy as CLI fills in the selected package and reads unknown values with `read` when the one-liner starts.
- Macros: wait condition steps. "Wait for activity" polls the resumed activity, "Wait for UI" polls `uiautomator dump` for a text, resource id or content description, and "Wait for log" waits for a new logcat line matching a regex. The timeout is 10 seconds by default; add `@20s` to the step text to change it. A wait that times out fails the step on that device.
- Macros: check steps turn a macro into a lightweight UI test. "Check UI" and "Check activity" fail unless the element or activity is shown right now, and "Check no log" fails when a logcat line matching a regex was written since the run started. A failed check marks that device's run as failed with the reason in "Last run".
- Macros: "Repeat" plays a macro a set number of times or until stopped, and "Speed" (0.5x, 1x, 2x) scales the waits between steps. Both are saved. "Last run" shows the number of runs per device and which run failed, and Copy as CLI wraps the steps in a loop.
- Macros: a "Run macro" step plays another saved macro in place, so shared parts like logging in live in one macro. Add it from the "Step type" dropdown or with the new button on a saved macro. Missing macros and macros that call themselves are reported before anything runs, failures inside a nested macro point at the step that called it, and Copy as CLI inlines nested macros.
- Macros: the "Record device touches" switch also records taps, swipes and long presses made on the first target's screen (read with getevent). Only the first finger is recorded, and the device should be in its natural orientation.
- Macros: saved macros can have a global keyboard shortcut (keyboard button on the row), checked for clashes with custom buttons. The tray menu has a Macros submenu to play or stop a macro.
- Shortcuts: one registry (`ShortcutStore`) now owns every global shortcut and maps it to an action (custom button, macro or built-in). A shortcut can belong to only one action, and existing custom button and macro shortcuts are migrated automatically.
- Shortcuts: built-in actions catalog (`BuiltInAction`) that can be bound to global shortcuts: play or stop the editor macro, toggle macro recording, screenshot, toggle screen recording, restart app, clear data and restart, Back, Home, Recents, Power, open deep link from clipboard, type clipboard text, toggle dark mode, auto rotation and airplane mode, and show or hide the window. Create bug report bundle and switch to the next device profile are included.
- Shortcuts: new Shortcuts page in the sidebar lists every built-in action, macro and custom button with an editable shortcut field, warns when a shortcut is already used by another action, can clear all shortcuts, and exports or imports them as a text file.
- Shortcuts: when a shortcut fires while the window is minimized or not focused, a tray notification reports the result (done or the error). Custom buttons report their output, macros report pass or fail per run; other actions report a problem only if it is logged immediately.
- Bug report bundle: Misc > "Bug report bundle" (and a global shortcut action) zips a screenshot, the last 2000 logcat lines, `getprop` and the selected app's version to the Desktop, one zip per target, with an optional 10 second screen recording.
- Screenshots: new Screenshots page. Screenshots from the camera button and the shortcut are now saved to `~/.adbugger/screenshots` (not the Desktop) as `snap_<serial>_<time>.png` and shown as a thumbnail grid. Click one to copy it to the clipboard, delete it, or mark it with rectangles and arrows (saved as a new `_edit` copy). The page can also open the folder.

## 1.0.9 (2026-11-30)

- UI and UX (user experience) pass over most pages: card based layouts with icons and short explanations of when to use what.
  - Welcome: slightly larger text.
  - Targets > Connect, Emulators (Run and Create device), Packages > Launcher, Keyboard, Ports, Macros, Custom buttons, Scaling and Misc: redesigned.
  - Packages: the right side action buttons stay visible on every tab. Dropdowns (Create device, Device packages) are fixed.
  - Packages > Deeplinks: save deeplinks with a title and search the saved ones.
  - Device > Features: the refresh button sits in the same place as on Properties.
  - Custom buttons: a labeled "Runs in" selector replaces the cycling mode button, and the last run output is shown on the page.
  - Shell: looks and behaves like a terminal window, with an inline prompt, history, auto-scroll, `clear`, Ctrl+C and Ctrl+L.
  - Scaling: preset tiles, a validated custom value and a reset per setting, plus Reset all.
  - Misc: locking an orientation turns auto-rotate off first, so it takes effect.
- Shell: a switch turns loading of `~/.zprofile` and `~/.zshrc` on or off (saved, on by default). Computer mode runs every command in one long lived zsh session that loads `~/.zprofile` and `~/.zshrc` (if they exist), so `cd`, `export`, aliases and functions carry over.
- Shell: a Computer / Device switch; Device mode runs commands with `adb shell` on the selected targets and asks you to select a target if none is selected. It starts in `/sdcard`, remembers `cd`, and runs pipes and `&&` on the device.
- Macros: reorder steps, edit commands and waits, add commands by hand after recording, and copy a macro as a one-line CLI (command-line interface) command for the selected targets.
- Ports: reverse rules now use both ports you enter (before, the "from" port was used twice).
- Removed the Shared buffer page.
- Shell: Computer and Device modes keep separate output, command history and draft line, so switching tabs no longer mixes them.
- Sidebar: fixed the selection highlight drifting below the selected item when the sidebar is collapsed.
- New app icon (green to cyan bug, matching the in-app logo) for macOS, Windows, Linux and the tray.

## 1.0.8 (2026-11-30)

- Shell: new page to run commands on the host computer with live streamed output, a Stop button, command history (Up/Down) and `cd` support.
- Custom buttons: new page to save adb shell, local shell or Terminal window commands as buttons (with sample buttons), each with an optional system wide shortcut that works while other apps are focused (macOS needs the Accessibility permission).
- Emulators: Create Device tab (avdmanager, from installed system images), delete button with confirmation, and an Extra arguments field appended to the emulator launch command.
- Shared buffer: new page to hold several named texts (for example logins of different test users), copy any to the system clipboard, edit and delete them. Entries persist.

## 1.0.7 (2026-11-30)

- Linux support: added a DEB package target (`./gradlew packageDeb`) and a Linux job in the release workflow that publishes `ADBugger-<version>.deb` (issue #37).
- Macros: new Macros page records taps, swipes, keys and text with the timing between them (plus manual delays), and saves, edits, plays and deletes macros on the selected targets. Macros can be exported to a text file (checked ones, or all) and imported back.
- Screen recording: a Record/Stop button in the top bar and tray runs `adb shell screenrecord` on the selected targets (up to 180 seconds), then pulls the MP4 to the Desktop.
- Windows: fixed SDK paths missing a separator before the `adb` and `emulator` commands (issue #40).

## 1.0.6 (2026-11-30)

- Theme switching: added a light theme. Toggle it in Settings; the choice is saved. Colors now come from switchable palettes in `MyColors`, and hardcoded white/gray text colors were replaced with theme tokens.
- Input page: send taps and swipes (pixel coordinates, swipe duration) to the selected targets via `input tap` and `input swipe`. A phone-shaped card sends a tap on click and a swipe on drag, scaled to the device resolution (editable, default 1080x2400).
- Modern UI redesign: new dark theme and design tokens (colors, dimensions, motion), grouped and collapsible sidebar with sliding indicator, grouped top bar actions, new status bar, segmented tabs, restyled tables, fields and buttons, animated page transitions and hover/press feedback. README screenshots added under `docs/screenshots/`.
- Added unit tests (kotlin-test, mockk, coroutines-test) with a JaCoCo coverage report (`./gradlew test jacocoTestReport`). Logic, state, terminal and process layers are covered; Compose UI is not.
- Fixed:
  - Install timeout: `adb install` now allows 5 minutes (was 5 seconds). On timeout, the log shows the output captured so far.
  - Emulator killed after 5 seconds: the emulator now launches as a detached process that is not waited on or killed. Wipe-and-launch works the same way.
  - Device connected via network: the `adb connect` and `adb pair` timeout is now 30 seconds. The device list parser skips daemon messages and blank lines, so a network serial like `192.168.1.5:5555` is not dropped or corrupted. This is a best-guess fix and has not been tested with a real network device.
  - Official macOS release: added entitlements, the developer-tools app category, minimum macOS 12, and the `java.prefs` module. Signing and notarization only run when the `MACOS_SIGN_IDENTITY` and `MACOS_NOTARIZATION_*` secrets are set; add those secrets and a Developer ID certificate on the runner.
  - Launch component names: the component name is now saved per selected package.
  - Permissions: the input accepts `CAMERA`, `android.permission.CAMERA`, or a full manifest line. The prefix is removed automatically, and an example is shown on the page.
  - Device features tab: a new Features tab runs `adb shell pm list features`, with search and copy.
- Updated dependencies (Gradle 9.9.3, Kotlin 2.4.21, Compose 1.12.2, Koin 4.2.2), added a version catalog and Dependabot.
