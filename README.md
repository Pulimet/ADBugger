[![Stable version](https://img.shields.io/badge/Stable_Version-1.0.5-blue)](https://github.com/Pulimet/ADBugger/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-brightgreen.svg)](https://github.com/Pulimet/ADBugger/blob/master/LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-green.svg)](https://kotlinlang.org/docs/releases.html)
[![Compose](https://img.shields.io/badge/Compose-1.12.2-green.svg)](https://github.com/JetBrains/compose-multiplatform/releases/latest)

[![platform - macOS](https://img.shields.io/badge/platform-macOS-000.svg?logo=apple&style=for-the-badge)](https://developer.apple.com/ios)
[![platform - windows](https://img.shields.io/badge/platform-Windows-0067b8.svg?logo=windows&style=for-the-badge)](https://www.microsoft.com/en-us/windows)

ADBugger is a desktop tool for debugging and QA of Android devices and emulators. It simplifies testing, debugging, and performance analysis, offering device management, automated testing, log analysis, and remote control capabilities to ensure smooth app performance across different setups.

*Core Functionality*

- **Device Management:** List connected devices and emulators, and start and stop emulators.
- **Package Management:** Install APKs, list installed apps, and grant and revoke permissions.
- **ADB Commands:** Execute ADB commands on selected targets.
- **Log Management:** View and filter Android device logs (Logcat).
- **Input Simulation:** Send input events (buttons, keyboard) to devices.
- **Port Forwarding:** List and reverse specific ports.
- **One To All:** Execute commands simultaneously on multiple devices.
- **Educating:** Display the underlying commands used.

**Tech stack**

- Kotlin 2.4.21 (JVM) with Compose Multiplatform Desktop 1.12.2
- Koin 4.2.2 for dependency injection
- Gradle 9.9.3 (wrapper), packaged as DMG (macOS) and MSI (Windows)
- Requires a JDK and the Android SDK platform-tools (`adb`) on the machine

**Build and run**

```
./gradlew run         # launch the app
./gradlew packageDmg  # macOS installer
./gradlew packageMsi  # Windows installer
```

Dependency upgrade history: [DEPENDENCY_UPDATE_PLAN.md](DEPENDENCY_UPDATE_PLAN.md).

<img width="600" alt="image" src="https://github.com/user-attachments/assets/500e92a4-384d-4876-adf9-6217af81ad85">

------
**Roadmap:**
- https://github.com/users/Pulimet/projects/1
------
**Release notes:**
- https://github.com/Pulimet/ADBugger/releases
------
