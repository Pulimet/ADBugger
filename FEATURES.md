# ADBugger Features

Desktop app (Kotlin, Compose Multiplatform; macOS, Windows and Linux) that wraps `adb`, `emulator` and related Android SDK tools in a GUI. Each feature below maps to a sidebar page (see `MenuItemId` in `src/main/kotlin/ui/navigation/sidebar/`). Page code lives in `src/main/kotlin/ui/sections/`, command strings in `src/main/kotlin/terminal/commands/`.

## Cross-cutting behavior

- **One To All:** Most commands run against the selected target(s). Selecting "All Devices / Emulators" runs the command on every connected target (`AppStore.ALL_DEVICES`).
- **Educating:** Every executed command is echoed to the ADB Logs page so users can see the underlying command.
- **Persistence:** Selected targets, selected package and favorite packages are stored in preferences (`pref/Pref.kt`).
- **Settings-driven paths:** `adb` platform-tools path and emulator path are configurable and validated.
- **Status bar** at the bottom of the window shows a connection indicator (pulses when targets are connected), the current target and the selected package (`ui/navigation/StatusBar.kt`).
- **Look and feel:** dark theme built from shared tokens in `ui/theme/` (`MyColors`, `Dimensions`, `Motion`, `AppTheme`). Animated page transitions, sliding tab and sidebar indicators, expandable cards, and hover and press feedback on buttons.
- **Sidebar:** pages grouped into Connect, Apps, Device, Interact and Diagnose; collapsible to an icon rail with tooltips.

## Pages

### Welcome
- App description, version, and release notes history.

### Targets (Devices)
Tabs: **Select**, **Connect**.
- List connected devices and emulators, refresh list.
- Select one, several, or all targets (radio/checkbox selection).
- Kill emulator.
- Device profiles (Select tab): save the selected targets under a name, select them again with one click, and cycle profiles from the top bar button or the "Switch to the next device profile" shortcut action. Only connected targets are selected.
- Device info card (Select tab): model, Android version and API, resolution, density, battery, storage and Wi-Fi IP of the first selected (or first connected) device, read in one shell call; refresh button.
- ADB server control: start server, kill server, USB mode, disconnect all.
- Wireless connection: `adb tcpip <port>`, `adb connect <ip:port>`, `adb disconnect <ip:port>`, `adb pair <ip:port> <code>`, get device IP.
- Wireless safety: after `adb tcpip` a banner warns the device stays in TCP mode and offers Back to USB mode and Disconnect all. Network targets (`ip:port`, mDNS) get a Wi-Fi tag in the list and a status bar item. A switch disconnects Wi-Fi devices when the app closes (off by default).

### Emulators
Tabs: **Run Emulator**, **Create Device**.
- List available AVDs, refresh, kill all running emulators.
- Launch emulator with expandable launch properties (for example wipe data, proxy options, an Extra arguments field appended to the command, and other emulator flags; see `RunEmulatorParams`).
- Delete a virtual device (with confirmation) and create one with avdmanager from an installed system image and device profile.
- Install system images with sdkmanager by entering an API level, image type and CPU architecture; accept SDK licenses beforehand.

### Packages
Tabs: **Device Packages**, **Favorites**, **Launcher**, **Deep Links**, **Intents**.
- Load installed packages with a package type filter (all, third party, system, and so on) and search.
- Select a package; mark or unmark as favorite.
- Per-package commands (launch, stop, clear data, uninstall, and similar; see `PackageCommands.kt` and `PmCommands.kt`).
- State group: Disable (`pm disable-user --user 0`), Enable, Remove for user 0 (confirmed, `pm uninstall --user 0`) and Restore (`pm install-existing`). Block or unblock the Play Store (confirmed).
- Background apps: Stop all 3rd party (skips favorites and a keep list), Kill cached processes. Both are palette actions and tray items.
- Components dialog: parses `dumpsys package` into activities, services, receivers and providers; enable, disable (`pm enable|disable pkg/cls`), start (`am start|startservice|broadcast -n`) and copy the name. Only components with intent filters and providers are listed.
- Install APKs via file dialog.
- Launcher: get activities of a package and launch a component (`com.app/com.app.MainActivity`) with optional extras (key, value, type).
- Deep links: open `scheme://url` intents.
- Intent builder: compose `am start`, `am broadcast` or `am startservice` with action, data, MIME type, categories, component, flags and typed extras, preview the command, send it and save intents by title.

- **App Data tab:** for the selected debuggable package (run-as), lists SharedPreferences files and databases, shows preference values, pulls a database with its `-wal`/`-shm` files, backs up the data folder to a tar archive and restores one. Files go to `~/.adbugger/files`.

### Permissions
- Add (grant) or remove (revoke) a permission for the selected package; the `android.permission.` prefix is optional.
- Remove all permissions, show granted permissions with status.
- Searchable catalog of normal, dangerous and special Android permissions.

### Keyboard (Input)
- Send text to the device(s) with backspace.
- Macros page is compact: the option switches share one row with hover descriptions, and the recorder steps, saving notes and export notes sit behind small "explain" links that show a hover popup.
- Page links: help text that points to another page is a clickable link that opens it (for example Macros to Remote input).
- Touch pad: click to tap and drag to swipe. Capture shows the device screen inside the pad (refreshed after each touch) so you can see what you are touching; Mirror opens a live scrcpy window.
- Send key events from the full Android `KEYCODE` list (HOME, BACK, VOLUME, POWER, media, DPAD, TV keys, and others).
- Tap and swipe panel (coordinates in pixels, swipe duration in ms) and a phone-shaped card: click to tap, drag to swipe.
- Arrow, letter, number and custom input panels; keyboard events from the host can be converted to key codes (`utils/KeysConverter.kt`).

### Custom buttons
- Save adb shell, local shell or Terminal window commands as buttons, seeded with samples.
- Optional global shortcuts (modifier plus letter, digit or F1-F12) work while other apps are focused. macOS needs the Accessibility permission. All shortcuts live in one registry, so a shortcut can only belong to one action (custom button, macro or built-in action). Built-in actions cover screenshot, screen recording, restart, Back/Home/Recents/Power, clipboard deep link and text, dark mode, rotation, airplane mode, bug report bundle, switching device profile and showing the window. The Shortcuts page edits them all in one place, warns about clashes, and exports or imports them. When a shortcut fires while the window is hidden or unfocused, a tray notification shows the result.

### Shell
- Run any command on this computer from the Shell page: output (stdout and stderr) streams live, Stop kills the process, Up/Down recall history, and `cd` changes the working directory for later commands. Every command runs in one long lived zsh session, so `cd`, `export`, aliases and functions (for example `prx`) carry over. The session loads `~/.zprofile` and `~/.zshrc` when they exist; a switch at the top turns this off and restarts the session. Typing `exit` ends the session and the next command starts a new one.
- Switch to Device mode to run `adb shell` commands on the selected targets instead (a message asks you to select a target if none is selected). Device mode starts in `/sdcard` (the device root is read-only) and `cd` is remembered between commands; pipes and `&&` run on the device.
- Computer and Device modes each keep their own output, command history and draft line.

### Macros
- Record taps, swipes, keys and text with the timing between them, add manual delays, then save, edit, play and delete macros on the selected targets (all connected devices when none is selected, resolved once per run). Each step runs on all targets in parallel, so timing matches on every device. The "Independent timelines" switch lets each device replay the macro at its own pace instead.
- After each run, see per-device results: passed, failed or stopped, the first failing step, duration and error output. "Stop on error" makes a failing device skip the rest of the macro while the others continue.
- Taps and swipes are recorded as screen percentages and scaled to each device's resolution at playback, so the same macro works on different screen sizes.
- Step types: adb shell command, wait, tap, swipe, host adb command (`adb -s <serial> ...`), computer command (runs once on this machine), launch app, stop app and screenshot (saved to `~/Desktop` as `<name>_<serial>_<time>.png`).
- Wait conditions: wait for an activity, a UI element (text, resource id or content description) or a logcat line (regex), with a per-step timeout (10 s by default, `@20s` to change). A timeout fails the step.
- Checks (assertions): the screen shows a UI element, an activity is shown, or no logcat line matched a regex since the run started. A failed check fails that device's run, so macros work as lightweight UI tests.
- Repeat a macro a set number of times or until stopped, and play it at 0.5x, 1x or 2x speed.
- Call one saved macro from another with a "Run macro" step; cycles and missing macros are caught before the run.
- Record taps, swipes and long presses made directly on the device screen with "Record device touches" (first finger only, natural orientation). Packages page actions (Open, Close, Restart, Clear data) are recorded too.
- Give a saved macro a global keyboard shortcut, or play it from the tray Macros menu.
- Reorder and edit steps, and add any step type by hand after recording.
- Variables in step text: `${package}` (the selected package), `${serial}` (each device) and `${text:Label}` (asked in a dialog before each run, or read in the terminal by the CLI one-liner).
- Copy a macro as a one-line shell command (`adb -s <serial> shell ...; sleep ...`) that supports every step type for the selected targets, or for every connected device when none is selected. Commands run on several devices in parallel.
- Export macros (checked ones or all) to a text file and import them back.

### iOS mode (macOS only)
A segmented `Android | iOS` switch at the top left of the window (macOS only) reuses the same pages, store and terminal. Pages without iOS support are hidden in iOS mode, and actions a target kind cannot do are disabled with a "Simulator only" or "Needs WDA" tooltip. Base tools come from Xcode (`xcrun simctl`, `xcrun devicectl`). Optional tools are detected in Settings and never bundled: AXe (simulator input), libimobiledevice and pymobiledevice3 (real device extras), and WebDriverAgent (real device input). Every command is echoed to the ADB Logs page.
- Simulators page (in place of Emulators): list by runtime, boot, shut down, erase, clone, delete, create from a device type and runtime, and download an iOS runtime.
- Devices: booted simulators and connected iPhones (USB or Wi-Fi) with a device info card. Select one, several or all, and save profiles.
- Apps (in place of Packages): list, search, favorites, app info, launch, terminate, uninstall, install `.app` or `.ipa`, open URLs and universal links, and read the app data container (full on simulators, partial on devices).
- Permissions and privacy: grant, revoke and reset by service (simulators only).
- Remote input: text, hardware buttons, clipboard, tap and swipe pad, and touch pad. Simulators use AXe, real devices use WebDriverAgent.
- Screenshots, screen recording and mirror: gallery with annotations for both target kinds, recording and live mirror on simulators, and an interactive WebDriverAgent mirror on devices.
- Logs: live log stream with filters, a crash detector, and a diagnostics bundle.
- Performance: CPU, memory and frame charts with CSV export.
- Files: browse and transfer files in app containers and media.
- Device controls: appearance, orientation, content size, increased contrast, location, network conditions, status bar battery, locale, volume and a settings browser, plus iOS-only extras.
- Shell page: Device mode runs commands inside the selected simulators with `xcrun simctl spawn` (real devices have no shell).
- Custom buttons: the "iOS command" type runs on this computer per selected target, with `${udid}` and `${bundle}` (the selected app) as variables. Seeded with samples (open URL, push notification, screenshot). Android only types are hidden in iOS mode.
- Macros are per platform (saved with an `@platform IOS` line). iOS steps: simulator shell, open URL, launch and stop app, screenshot, wait and check UI or log, plus tap, swipe and keys through AXe on simulators. Steps that need a simulator are skipped on real devices. Recording captures the iOS input page (keys, text, taps, swipes). "Copy as command" emits `xcrun simctl` and `axe` one-liners.
- Shortcuts, the palette and the tray hide Android only actions in iOS mode.

#### WebDriverAgent setup (optional, real device input)
WebDriverAgent (WDA, `appium/WebDriverAgent`, BSD license) is an XCTest runner that exposes tap, swipe, text, buttons, alerts, clipboard, UI tree and a screen stream on a real iPhone. Without it every other feature keeps working.
1. Install Xcode, plus `libimobiledevice` (for `iproxy`) with Homebrew. On iOS 17 and later also install `pymobiledevice3` and start its tunnel when Settings asks for it.
2. On the iPhone: turn on Developer Mode, trust the developer certificate, turn on Settings > Developer > Enable UI Automation, and keep the device unlocked for the first build.
3. In Settings > iOS > WebDriverAgent, choose your Team ID (listed from your code signing identities), set a bundle id prefix, and press Build. The pinned WDA tag is cloned to `~/.adbugger/wda/<tag>` and built with `xcodebuild build-for-testing`.
4. Start WDA from the device card. The status bar shows "WDA: Ready" once the runner answers on forwarded ports 8100 (control) and 9100 (screen).
5. A free Apple ID signature expires every 7 days (the card warns before it does and rebuilds in one click). A paid Developer Program account lasts one year.

### Ports
- `adb reverse` (device port to machine port) and `adb forward` (machine port to device port): add, list, clear all. Presets such as 8081 and 9090.

### Scaling
- Font scale (0.85, 1.0, 1.15, 1.3, custom).
- Screen density (reset, presets, custom).
- Display size (reset, presets, custom WxH).

### Screenshots
- Screenshots from the top bar camera button, the Shortcuts action and this page are saved to `~/.adbugger/screenshots/snap_<serial>_<time>.png` and shown in a thumbnail grid (newest first).
- Click a screenshot to copy it to the clipboard, delete it, or draw rectangles and arrows (drag, undo, clear). Save copy writes a `_edit` file and keeps the original. Open folder shows the files.

### Files

Browse the first selected device with `ls -la`: open folders, go up, type a path, pull files or whole folders to `~/.adbugger/files`, push a file into the open folder, delete entries. The sandbox switch browses the selected package's private storage through `run-as` (debuggable apps only).

Folder pull keeps the structure under `~/.adbugger/files/<serial>/<folder>`, skips files with the same size and modification minute (device time is assumed to match this computer), shows progress, can be cancelled and logs a summary. Symbolic links are not followed.

### Performance

Start/Stop a monitor on the first selected device: CPU (total and selected package), package memory (PSS), janky frame percent, battery level and temperature as live line charts of the last 120 readings, one poll every 2 seconds. Export CSV saves to `~/.adbugger/files/performance`.

### Logcat
- Start and stop logcat streaming with buffer, format, level, tag and search filters.
- Copy all, clear view, clear device logcat.
- Crash detector: crashes (`FATAL EXCEPTION`) and ANRs are highlighted, copying one copies the whole stack trace, and a tray notice shows the app name.
- Save logs and save bugreport to file (Desktop, or the home folder when there is none; existing files are kept and a number is added).
- Listen to or stop listening to activity changes.

### ADB Logs
- History of commands executed by the app and their output; copy all and clear.

### Device (Props)
Tabs: **Properties**, **Features**.
- Fetch and search `getprop` system properties and `pm list features` device features.

### Device controls (formerly Misc)
- Airplane mode on/off, Wi-Fi mode, screen rotation (auto on/off, landscape, portrait, reversed), location mode.
- Developer options: On/Off for show taps, pointer location, layout bounds, GPU overdraw and don't keep activities (`settings put` / `setprop`, with a UI refresh for the debug properties); animation scale presets (Off, 0.5x, 1x, 2x, 5x) for the window, transition and animator scales.
- Network simulation: mobile data on/off (`svc data enable|disable`); emulator network speed and latency presets via the emulator console (`adb -s <serial> emu network speed|delay`, emulators only); HTTP proxy apply/remove (`settings put global http_proxy`).
- Locale, time and battery: language tag (`settings put system system_locales`), time zone and date/time (`cmd alarm set-timezone|set-time`, automatic time turned off, restore button), battery level, unplug and reset (`dumpsys battery`); presets for each, input validated.
- Settings tab: browse `settings list` for the system, secure and global namespaces, edit values, and run `content query` with a result table.
- Default apps: show and set the browser, dialer, SMS, home and assistant roles (`cmd role`, Android 10+).
- Mock location: set latitude and longitude, save named places and pick the mock provider action.
- Screen and power: stay awake modes, screen timeout presets, doze on/off and per-stream volume limited to the device range (`cmd media_session`, with volume key fallback).
- Hotspot and network status: `cmd wifi start-softap|stop-softap` (passphrase 8 to 63 characters validated), plus Wi-Fi, mobile data, IP and SIM state with a raw output view. Parsing is best effort.
- Telephony tab: call and end call, add a contact, compose an SMS (the device still sends it), clear messages or contacts after confirmation. Numbers are validated and text is shell quoted.
- Car mode (`cmd uimode car yes|no`), sensor privacy for microphone and camera (`cmd sensor_privacy`, Android 12+) and a sensor list from `dumpsys sensorservice`.
- Bug report bundle: zips a screenshot, the last 2000 logcat lines, `getprop` and the selected app version (`dumpsys package`) to the Desktop (or the home folder when there is none) as `bugreport_<serial>_<time>.zip`, one per target, with an optional 10 second recording. Also a built-in shortcut action.

### Settings
- Platform tools (ADB) path with check, emulator path, refresh.
- View environment variables detected for the app process.

- **Command palette:** Ctrl+K / Cmd+K opens an overlay that fuzzy-searches pages, built-in actions, macros and custom buttons; Enter runs the selected item.

- **Interface zoom and log search:** Ctrl+Plus, Ctrl+Minus and Ctrl+0 (Cmd on a Mac) zoom the interface between 70% and 160% and reset it; the choice is remembered. Ctrl+F / Cmd+F focuses the search box of a log panel. Closing the window while wireless targets are connected shows "Disconnecting devices..." until they are disconnected (at most 2 seconds).

- **Screen mirror**: top bar Mirror button or palette action launches scrcpy for the selected devices, after checking that scrcpy is installed (otherwise the log explains how to install it). Set and check the scrcpy folder in Settings.

## Desktop integration

- **Screen recording:** the top bar Screen rec button (also in the tray) runs `screenrecord` on the selected targets (all connected devices if none selected), up to 180 seconds (Android limit). Stop ends it early; the MP4 is pulled to the Desktop and removed from the device.
- **Top bar:** logo, grouped device actions (navigation keys, settings, power, day and night mode, snapshot, screen recording), toggles for Input forwarding and Logs; an Update button that appears when a newer GitHub release exists (checked once at launch; opens the release page or, on macOS, copies the Homebrew upgrade command, `model/UpdateChecker.kt`); menu bar with Exit (`TopMenuBar.kt`).
- **System tray:** Basic Controls, Package Commands, Screen rec/Stop, Show/Hide window, Quit (`Tray.kt`).
- Window position persistence (`WindowPosition.kt`).
- Packaging: native DMGs for Apple silicon (arm64) and Intel (x64) on macOS, MSI (Windows) and DEB (Linux) via Gradle; release workflow in `.github/workflows/release.yml`.
