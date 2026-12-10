[![Stable version](https://img.shields.io/badge/Stable_Version-1.3.0-blue)](https://github.com/Pulimet/ADBugger/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-brightgreen.svg)](https://github.com/Pulimet/ADBugger/blob/master/LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-green.svg)](https://kotlinlang.org/docs/releases.html)
[![Compose](https://img.shields.io/badge/Compose-1.12.2-green.svg)](https://github.com/JetBrains/compose-multiplatform/releases/latest)

[![platform - macOS](https://img.shields.io/badge/platform-macOS-000.svg?logo=apple&style=for-the-badge)](https://developer.apple.com/ios)
[![platform - windows](https://img.shields.io/badge/platform-Windows-0067b8.svg?logo=windows&style=for-the-badge)](https://www.microsoft.com/en-us/windows)
[![platform - linux](https://img.shields.io/badge/platform-Linux-fcc624.svg?logo=linux&style=for-the-badge&logoColor=black)](https://www.linux.org/)

![ADBugger](docs/screenshots/packages.png)

ADBugger is a desktop tool for debugging and QA of Android devices and emulators, and on macOS of iOS simulators and iPhones. It simplifies testing, debugging, and performance analysis, offering device management, automated testing, log analysis, and remote control capabilities to ensure smooth app performance across different setups.

**Documentation website:** https://pulimet.github.io/ADBugger/ (feature tour and screenshots of every page in dark and light mode).

*Core Functionality*

- **iOS mode (macOS):** Switch the segmented `Android | iOS` control to manage Xcode simulators and real iPhones with the same pages: apps, permissions, remote input, logs, performance, files, device controls, shell, macros and custom buttons. Uses `xcrun simctl` and `devicectl`; optional AXe, libimobiledevice, pymobiledevice3 and WebDriverAgent add input and extras (see [FEATURES.md](FEATURES.md)).
- **Devices and Emulators:** List connected devices and emulators, select one, several or all, connect wirelessly (`tcpip`, `connect`, `pair`), save device profiles, and create, start and stop emulators. A device info card shows model, Android version, resolution, battery, storage and IP.
- **Packages:** Install APKs, list installed apps, favorites, launch components, open deep links, build and send intents, manage permissions, disable, remove or restore apps, stop all background apps, and inspect a package's components.
- **App Data:** Inspect SharedPreferences and databases of debuggable apps, pull databases, and back up or restore the data folder.
- **Logs:** View and filter Logcat with a crash and ANR detector, and review the commands the app ran (ADB Logs).
- **Performance:** Live CPU, memory, janky frames, battery and temperature charts with CSV export.
- **Files:** Browse a device file system, pull (files or incremental folders), push and delete files, including private app storage.
- **Screenshots and Mirror:** Capture and annotate screenshots, record the screen, and mirror devices live with scrcpy.
- **Remote input:** Send text, key events, taps and swipes to devices.
- **Macros:** Record input with delays, add waits and checks (UI element, activity, logcat), replay on many devices in parallel, repeat, nest and copy as a one-line shell command.
- **Device controls:** Toggle airplane mode, rotation, developer options, animation scales, network simulation, locale, time and battery, default apps, mock location, screen and power, hotspot, telephony, a settings browser, car mode and sensor privacy, plus display scaling and bug report bundles.
- **Custom Buttons and Shortcuts:** Save commands as buttons and bind global shortcuts to buttons, macros and built-in actions.
- **Command palette:** Press Ctrl+K (Cmd+K on a Mac) to search pages, actions, macros and buttons. Ctrl+Plus, Ctrl+Minus and Ctrl+0 (Cmd on a Mac) zoom the interface, and Ctrl+F (Cmd+F) searches inside a log panel.
- **Shell:** Run commands on your computer or on devices (`adb shell`) with live output.
- **Port Forwarding:** List, forward and reverse ports.
- **One To All:** Execute commands simultaneously on multiple devices.
- **Educating:** Display the underlying commands used.

*Look and feel*

- Modern dark theme with green and cyan accents, rounded panels and consistent spacing.
- Sidebar grouped into Connect, Apps, Device, Interact and Diagnose, with a sliding selection indicator and a collapsible mode.
- Screen recording of selected targets from the top bar or tray.
- Update indicator in the top bar when a newer release is available.
- Grouped top bar actions and a status bar showing connection state, current target and package.
- Smooth animations: page transitions, sliding tab indicators, expandable cards, hover and press feedback.

**Tech stack**

- Kotlin 2.4.21 (JVM) with Compose Multiplatform Desktop 1.12.2
- Koin 4.2.2 for dependency injection
- Gradle 9.9.3 (wrapper), packaged as DMG (macOS), MSI (Windows) and DEB (Linux)
- Requires a JDK and the Android SDK platform-tools (`adb`) on the machine; iOS mode needs a Mac with Xcode

**Documentation**

- [FEATURES.md](FEATURES.md): detailed list of supported features per page.

**Project structure (where to look)**

```
src/main/kotlin/
  Main.kt, TopMenuBar.kt, Tray.kt, WindowPosition.kt   App entry, window, menu bar, system tray
  koin/         Dependency injection modules (Koin)
  store/        AppStore (state holder + user actions) delegating to controllers (logcat, perf, folder pull, files, shell, macro recording and playback), AppState, Status
  model/        Data classes (TargetInfo, Package, Extras, RunEmulatorParams)
  pref/         Persisted preferences (Pref, PreferenceDelegate)
  terminal/     Process execution
    Terminal.kt (with EmulatorTerminal and DeviceSettingsTerminal), CommandLauncher.kt, DefaultPath.kt, process/   Run adb/emulator commands
    commands/   Command string builders grouped by tool (pm, am, input, logcat, wm, ...)
  ui/
    Content.kt, MainContent.kt        Root layout
    navigation/                       SelectedPage (page routing by MenuItemId), sidebar, topbar, status bar
    sections/                         One package/file per page (target, emulator, packages, permissions,
                                      input, ports, scaling, logcat, AdbLogsPage, DevicePropsPage, misc,
                                      SettingsPage, welcome)
    widgets/                          Reusable composables (buttons, tabs, lists, text fields, tables, tooltip)
    theme/                            Design tokens: MyColors, Dimensions, Motion, AppTheme, hover and click animation
  utils/        Clipboard, escaping, key conversion, platform detection
src/main/composeResources/values/     UI strings (one XML per page)
src/main/resources/                   Icons, macOS entitlements
gradle/libs.versions.toml             Dependency versions
.github/workflows/                    CI (testing.yml) and release (release.yml)
```

Typical flow: a page in `ui/sections` calls an `AppStore` method, which builds a command from `terminal/commands`, runs it through `Terminal`, then updates `AppState` and logs the command.

**Build and run**

```
./gradlew run         # launch the app
./gradlew packageDmg  # macOS installer
./gradlew packageMsi  # Windows installer
./gradlew packageDeb  # Linux (Ubuntu/Debian) package
```

macOS (Homebrew): `brew install --cask Pulimet/tap/adbugger` (picks the Apple silicon or Intel build automatically). Release DMGs are `ADBugger-<version>-arm64.dmg` and `ADBugger-<version>-x64.dmg`.

Linux: install the release `.deb` with `sudo apt install ./ADBugger-<version>.deb`, and make sure `adb` is on your PATH.

Changelog: see [CHANGELOG.md](CHANGELOG.md).

**Screenshots**

| Devices | Logs |
|---|---|
| ![Devices](docs/screenshots/devices.png) | ![Logs](docs/screenshots/logcat.png) |
| **Emulators** | **Remote input** |
| ![Emulators](docs/screenshots/emulators.png) | ![Remote input](docs/screenshots/keyboard.png) |

------
**Roadmap:**
- https://github.com/users/Pulimet/projects/1
------
**Release notes:**
- https://github.com/Pulimet/ADBugger/releases
------
