export const repo = 'https://github.com/Pulimet/ADBugger';
export const releases = `${repo}/releases/latest`;

export type Highlight = { icon: string; title: string; text: string };

export const highlights: Highlight[] = [
  { icon: 'devices', title: 'One click, every device', text: 'Select one target, several, or all of them. Every command fans out to all selected devices and emulators in parallel.' },
  { icon: 'play', title: 'Macros as lightweight UI tests', text: 'Record taps, swipes and text, add waits and checks, then replay on any screen size with per-device pass or fail results.' },
  { icon: 'pulse', title: 'Live performance charts', text: 'CPU, memory, janky frames, battery level and temperature, polled every 2 seconds and exportable to CSV.' },
  { icon: 'bug', title: 'Crash aware logcat', text: 'Stream with filters. FATAL EXCEPTION and ANR blocks are highlighted and copy as one stack trace.' },
  { icon: 'keyboard', title: 'Global shortcuts', text: 'Bind screenshots, recordings, macros and custom commands to system-wide hotkeys that work while other apps are focused.' },
  { icon: 'devices', title: 'iOS mode on a Mac', text: 'Flip the Android | iOS switch to drive Simulators and real iPhones with the same pages, built on Xcode tools. Optional WebDriverAgent adds real device input.' },
  { icon: 'book', title: 'Learn the real commands', text: 'Every action echoes the exact adb command it ran, so the app doubles as an interactive adb reference.' },
];

export type Audience = { id: string; label: string; title: string; text: string; points: string[]; shot: string };

export const audiences: Audience[] = [
  {
    id: 'dev', label: 'Developers', title: 'Skip the terminal gymnastics',
    text: 'Everything you normally type into a terminal, one click away and applied to every target at once.',
    points: [
      'Launch activities, fire deep links and build full am start / broadcast intents with typed extras',
      'Inspect SharedPreferences and databases of debuggable apps, pull or restore app data',
      'Browse the device or the app sandbox, push and pull files',
      'adb reverse / forward presets for Metro (8081) and local servers',
      'A persistent zsh shell, or adb shell on every selected device',
    ],
    shot: 'packages',
  },
  {
    id: 'qa', label: 'QA engineers', title: 'Reproduce, record, report',
    text: 'Turn repetitive manual checks into macros and capture everything a bug report needs in one go.',
    points: [
      'Record macros once, replay on several devices with pass, fail and timing per device',
      'Wait for activities, UI elements or logcat lines, and assert on them',
      'Bug report bundle: screenshot, last 2000 logcat lines, getprop and app version in one zip',
      'Toggle airplane mode, network speed, locale, time zone and battery level in seconds',
      'Annotate screenshots with arrows and rectangles, copy straight to the clipboard',
    ],
    shot: 'macros',
  },
  {
    id: 'all', label: 'Everyone else', title: 'Android, without memorizing adb',
    text: 'Product managers, designers and support teams get a friendly window into any connected device.',
    points: [
      'Mirror the screen with scrcpy and record MP4s straight to the Desktop',
      'Change font scale, density and display size to preview accessibility settings',
      'Send text and key presses from your computer keyboard',
      'Create and launch emulators without opening Android Studio',
      'Command palette (Cmd/Ctrl + K) finds any page or action instantly',
    ],
    shot: 'device-controls',
  },
];

export type TourPage = { slug: string; title: string; text: string; bullets: string[] };
export type TourGroup = { id: string; name: string; blurb: string; pages: TourPage[] };

export const tour: TourGroup[] = [
  {
    id: 'connect', name: 'Connect', blurb: 'Get devices, emulators and ports ready.',
    pages: [
      { slug: 'devices', title: 'Devices', text: 'List, select and connect every target. Save groups of devices as profiles and cycle through them from the top bar.', bullets: ['Select one, several or all targets', 'Device info card: model, API, resolution, battery, storage, Wi-Fi IP', 'Wireless: tcpip, connect, pair and disconnect, with a Wi-Fi tag and a safety banner', 'ADB server start, kill and USB mode'] },
      { slug: 'emulators', title: 'Emulators', text: 'Launch AVDs with any flag, create new virtual devices and install system images without leaving the app.', bullets: ['Launch with wipe data, proxy and extra arguments', 'Create devices with avdmanager', 'Install system images with sdkmanager', 'Kill one or all running emulators'] },
      { slug: 'ports', title: 'Ports', text: 'Manage adb reverse and adb forward rules with presets for common development servers.', bullets: ['Device to machine and machine to device', 'Presets such as 8081 and 9090', 'List and clear all rules'] },
    ],
  },
  {
    id: 'apps', name: 'Apps', blurb: 'Everything about the packages under test.',
    pages: [
      { slug: 'packages', title: 'Packages', text: 'Find any installed package, mark favorites and run per-package commands. Launch activities, open deep links and compose intents.', bullets: ['Launch, stop, clear data, uninstall, install APK', 'Disable, enable, remove or restore apps, stop all background apps','Components dialog: activities, services, receivers, providers','Intent builder with action, data, flags and typed extras', 'App Data: SharedPreferences, databases, backup and restore', 'Saved deep links and intents'] },
      { slug: 'permissions', title: 'Permissions', text: 'Grant or revoke runtime permissions for the selected package and see what is granted right now.', bullets: ['The android.permission. prefix is optional', 'Revoke everything in one click', 'Searchable catalog of normal, dangerous and special permissions'] },
    ],
  },
  {
    id: 'device', name: 'Device', blurb: 'Inspect and reconfigure the device itself.',
    pages: [
      { slug: 'props', title: 'Device info', text: 'Fetch and search system properties and device features.', bullets: ['getprop with instant search', 'pm list features', 'Useful for checking build type, ABI and locale'] },
      { slug: 'device-controls', title: 'Device controls', text: 'Flip system settings that usually take five taps and a settings search.', bullets: ['Airplane mode, Wi-Fi, rotation and location', 'Developer options: show taps, layout bounds, GPU overdraw, animation scales', 'Network speed and latency, HTTP proxy, mobile data', 'Locale, time zone, battery simulation, font scale and density', 'Default apps, mock location, screen timeout, doze and volume','Hotspot, network status, telephony, car mode and sensor privacy','Settings browser with content query','One-click bug report bundle'] },
    ],
  },
  {
    id: 'interact', name: 'Interact', blurb: 'Drive devices from your keyboard.',
    pages: [
      { slug: 'keyboard', title: 'Remote input', text: 'Type into the device, send any Android key code, and tap or swipe on a phone-shaped pad.', bullets: ['Full KEYCODE list including media, DPAD and TV keys', 'Click to tap, drag to swipe, with a live screenshot of the device inside the pad', 'Forward your host keyboard to the device', 'Help text links jump straight to the page it mentions'] },
      { slug: 'shell', title: 'Shell', text: 'A long-lived zsh session on your computer, or adb shell on every selected device, with streaming output and history.', bullets: ['cd, export and aliases persist between commands', 'Device mode starts in /sdcard and remembers cd', 'Separate history and output per mode'] },
      { slug: 'macros', title: 'Macros', text: 'Record, edit and replay interaction scripts on all selected devices in parallel. Taps scale to each screen size.', bullets: ['Waits and checks for activities, UI elements and logcat', 'Repeat, change speed, stop on error', 'Compact layout with small switches; instructions and notes appear in hover popups behind "explain" links', 'Variables like ${package}, ${serial} and ${text:Label}', 'Copy as a one-line shell command, import and export'] },
      { slug: 'custom-buttons', title: 'Custom buttons', text: 'Save any adb shell, local shell or Terminal command as a button, optionally with a global shortcut.', bullets: ['Global shortcuts with modifiers, digits and F1-F12', 'One registry for buttons, macros and built-in actions', 'Clash warnings, export and import', 'Imported macros with shell steps need confirmation'] },
    ],
  },
  {
    id: 'diagnose', name: 'Diagnose', blurb: 'Find out what went wrong, and prove it.',
    pages: [
      { slug: 'logs', title: 'Logs', text: 'Stream logcat with buffer, format, level, tag and search filters. Crashes and ANRs stand out immediately.', bullets: ['Crash detector with tray notification', 'Copy a whole stack trace in one click', 'Save logs and full bugreports', 'ADB Logs tab: every command the app ran'] },
      { slug: 'performance', title: 'Performance', text: 'Live charts for the first selected device and package, the last 120 readings, one poll every 2 seconds.', bullets: ['Total and package CPU', 'Package memory (PSS)', 'Janky frame percent', 'Battery level and temperature, CSV export'] },
      { slug: 'gallery', title: 'Screenshots', text: 'Every screenshot lands in a gallery. Annotate with rectangles and arrows, then copy to the clipboard.', bullets: ['Newest first thumbnail grid', 'Draw, undo, clear and save a copy', 'Open the folder in one click'] },
      { slug: 'files', title: 'Files', text: 'Browse the device file system, or the private storage of a debuggable app through run-as.', bullets: ['Open folders, go up or type a path', 'Pull files or whole folders (only changed files), push and delete', 'Sandbox switch for app private data'] },
    ],
  },
  {
    id: 'ios', name: 'iOS (macOS)', blurb: 'The same workflow for Simulators and iPhones. Switch with the Android | iOS toggle at the top left.',
    pages: [
      { slug: 'ios-devices', title: 'iOS devices', text: 'Booted simulators and connected iPhones in one list, with profiles, a device info card and WebDriverAgent controls.', bullets: ['USB and Wi-Fi iPhones through devicectl', 'Select one, several or all targets', 'Start WebDriverAgent for real device input'] },
      { slug: 'ios-emulators', title: 'Simulators', text: 'Manage Xcode simulators without opening Xcode.', bullets: ['Boot, shut down, erase, clone and delete', 'Create from any device type and runtime', 'Download an iOS runtime'] },
      { slug: 'ios-packages', title: 'iOS apps', text: 'Find installed apps, launch with arguments and environment, and open universal links.', bullets: ['Launch, stop, restart, uninstall, install .app or .ipa', 'User, system and all filters with favorites', 'App data container browser'] },
      { slug: 'ios-permissions', title: 'iOS permissions', text: 'Grant, revoke or reset privacy permissions per app on simulators.', bullets: ['Camera, photos, location, contacts and more', 'Reset one service or all of them'] },
      { slug: 'ios-keyboard', title: 'iOS remote input', text: 'Type, press hardware buttons, tap and swipe. Simulators use AXe, real devices use WebDriverAgent.', bullets: ['Text, Home, Lock, Side and Siri', 'Clipboard copy and paste', 'Touch pad with capture and mirror'] },
      { slug: 'ios-device-controls', title: 'iOS device controls', text: 'Change appearance, orientation, content size, location, network conditions and more.', bullets: ['Dark and light appearance', 'Status bar battery, locale and volume', 'Settings browser'] },
      { slug: 'ios-logs', title: 'iOS logs', text: 'Live log stream with filters and a crash detector, plus a diagnostics bundle.', bullets: ['Filter by level, process and text', 'Save logs'] },
      { slug: 'ios-performance', title: 'iOS performance', text: 'Live CPU, memory and frame charts for the selected app.', bullets: ['CSV export'] },
      { slug: 'ios-settings', title: 'iOS tools and WebDriverAgent', text: 'Settings detect Xcode and the optional tools, and build WebDriverAgent signed with your Apple ID.', bullets: ['AXe, libimobiledevice, pymobiledevice3 detection with install hints', 'Team ID, bundle id prefix and tag', 'Free Apple ID signatures last 7 days'] },
    ],
  },
];

export const extraShots = [
  { slug: 'welcome', title: 'Home' },
  { slug: 'palette', title: 'Command palette' },
  { slug: 'settings', title: 'Settings' },
];

export const allShots: { slug: string; title: string }[] = [
  { slug: 'welcome', title: 'Home' },
  ...tour.flatMap((g) => g.pages.map((p) => ({ slug: p.slug, title: p.title }))),
  { slug: 'palette', title: 'Command palette' },
  { slug: 'settings', title: 'Settings' },
];

export const commands = [
  { action: 'Grant a permission', cmd: 'adb -s emulator-5554 shell pm grant com.example.app android.permission.CAMERA' },
  { action: 'Open a deep link', cmd: 'adb -s emulator-5554 shell am start -a android.intent.action.VIEW -d "example://home"' },
  { action: 'Reverse Metro port', cmd: 'adb -s emulator-5554 reverse tcp:8081 tcp:8081' },
  { action: 'Slow animations', cmd: 'adb -s emulator-5554 shell settings put global animator_duration_scale 5' },
  { action: 'Simulate low battery', cmd: 'adb -s emulator-5554 shell dumpsys battery set level 5' },
];

export const shortcuts = [
  { keys: ['Cmd/Ctrl', 'K'], text: 'Open the command palette' },
  { keys: ['Cmd/Ctrl', '+ / - / 0'], text: 'Zoom the interface in, out or back to 100%' },
  { keys: ['Cmd/Ctrl', 'F'], text: 'Search inside a log panel' },
  { keys: ['Enter'], text: 'Run the highlighted palette item' },
  { keys: ['Up', 'Down'], text: 'Recall shell history' },
  { keys: ['Your choice'], text: 'Global shortcuts for screenshots, recording, macros and custom buttons' },
];
