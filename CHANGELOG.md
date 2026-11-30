# Changelog

- 2026-11-30: Modern UI redesign: new dark theme and design tokens (colors, dimensions, motion), grouped and collapsible sidebar with sliding indicator, grouped top bar actions, new status bar, segmented tabs, restyled tables, fields and buttons, animated page transitions and hover/press feedback. README screenshots added under `docs/screenshots/`.
- 2026-11-30: Longer timeouts for install (5 min) and adb connect/pair (30 s) with partial output logged on timeout; emulator launch no longer killed after 5 seconds; more robust device list parsing for network devices; launch component is saved per package; permission input accepts prefix/manifest line with an example; "Features" tab (`pm list features`) in Device section; macOS signing, notarization and entitlements setup for official release.
- 2026-11-30: Updated dependencies (Gradle 9.9.3, Kotlin 2.4.21, Compose 1.12.2, Koin 4.2.2), added a version catalog and Dependabot.
