package docs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import io.mockk.mockk
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import model.CustomButton
import model.DeepLink
import model.DeviceInfo
import model.FileEntry
import model.FileListing
import model.MacroStepType
import model.Package
import model.Platform
import model.ios.IosApp
import model.ios.IosConnection
import model.ios.IosTarget
import model.ios.IosTargetKind
import model.PerfSample
import model.TargetInfo
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import pref.Pref
import store.AppStore
import terminal.Terminal
import ui.CommandPalette
import ui.Content
import ui.navigation.sidebar.IosPages
import ui.navigation.sidebar.MenuItemId
import ui.navigation.sidebar.SideBar
import ui.navigation.topbar.TopBar
import ui.theme.AppTheme
import ui.theme.MyColors
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test

/**
 * Renders every page in the dark and light theme for the documentation website, using placeholder data only.
 * Excluded from `./gradlew test`, run it with `./gradlew docsScreenshots`.
 */
class DocsScreenshotGenerator {
    // Compose needs layout, draw and state observation on one thread
    private val renderThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val outDir = File(System.getProperty("docs.screenshots.out") ?: "website/public/screenshots")

    @Test
    fun generate() {
        // Skiko unpacks its native library under the home folder, so load it before the swap below
        ImageComposeScene(1, 1).close()
        // Keeps the real home folder out of default paths shown in the UI
        System.setProperty("user.home", "/Users/dev")
        Pref.prefs.clear()
        Pref.prefs.put("adbPath", "/Users/dev/Library/Android/sdk/platform-tools/")
        Pref.prefs.put("emulatorPath", "/Users/dev/Library/Android/sdk/emulator/")
        Pref.prefs.put("scrcpyPath", "/opt/homebrew/bin/scrcpy")

        val store = AppStore(mockk<Terminal>(relaxed = true), TestScope()) { mockk(relaxed = true) }
        startKoin { modules(module { single { store } }) }
        try {
            val galleryDir = File.createTempFile("gallery", "").apply { delete(); mkdirs() }
            store.galleryDir = galleryDir
            seed(store)

            for (light in listOf(false, true)) {
                MyColors.isLight = light
                val dir = File(outDir, if (light) "light" else "dark").apply { mkdirs() }
                galleryDir.listFiles()?.forEach { it.delete() }
                // Shots of other pages fill the Screenshots page
                listOf(MenuItemId.DEVICES, MenuItemId.PACKAGES, MenuItemId.LOGS, MenuItemId.PERFORMANCE)
                    .forEachIndexed { i, page ->
                        val png = render(store, page, scale = 0.5f).encodeToData(EncodedImageFormat.PNG)!!.bytes
                        File(galleryDir, "snap_emulator-5554_17000000$i.png").apply {
                            writeBytes(png)
                            setLastModified(1_700_000_000_000L + i * 60_000L)
                        }
                    }
                store.refreshGallery()

                MenuItemId.entries.forEach { page -> save(render(store, page), File(dir, "${slug(page)}.webp")) }
                save(render(store, MenuItemId.PACKAGES, palette = true), File(dir, "palette.webp"))

                setState(store, store.state.copy(platform = Platform.IOS))
                IOS_PAGES.filter { it in IosPages.enabled }.forEach { page ->
                    save(render(store, page), File(dir, "ios-${slug(page)}.webp"))
                }
                setState(store, store.state.copy(platform = Platform.ANDROID))
            }
        } finally {
            MyColors.isLight = false
            stopKoin()
            renderThread.close()
        }
    }

    private fun slug(page: MenuItemId) = page.name.lowercase().replace('_', '-')

    private fun save(image: Image, file: File) {
        file.writeBytes(image.encodeToData(EncodedImageFormat.WEBP, 90)!!.bytes)
        println("Saved ${file.path}")
    }

    private fun render(store: AppStore, page: MenuItemId, palette: Boolean = false, scale: Float = 2f): Image {
        Pref.prefs.put("SideMenuSelectedPage", page.name)
        store.showPage(page)
        setState(store, store.state.copy(paletteOpen = palette))
        return runBlocking(renderThread) {
            val scene = ImageComposeScene(
                (WIDTH * scale).toInt(), (HEIGHT * scale).toInt(), Density(scale), coroutineContext = renderThread
            ) {
                AppTheme {
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().background(MyColors.bgDeep)) {
                            TopBar()
                            Row {
                                SideBar()
                                Content()
                            }
                        }
                        if (store.state.paletteOpen) CommandPalette()
                    }
                }
            }
            var image: Image? = null
            repeat(FRAMES) { i ->
                Snapshot.sendApplyNotifications()
                image = scene.render(i * 50_000_000L)
                // Lets image loading continuations run on this thread between frames
                delay(10)
            }
            scene.close()
            image!!
        }
    }

    private fun setState(store: AppStore, state: AppStore.AppState) {
        AppStore::class.java.getDeclaredMethod("setState", AppStore.AppState::class.java)
            .apply { isAccessible = true }
            .invoke(store, state)
    }

    private fun seed(store: AppStore) {
        val serials = listOf("emulator-5554", "emulator-5556", "R5CT00EXAMPLE")
        setState(
            store, store.state.copy(
                targetsList = serials.map { TargetInfo(it, "device") },
                selectedTargetsList = serials.take(2),
            )
        )

        store.saveProfile("QA")
        setState(store, store.state.copy(selectedTargetsList = listOf(serials[0])))
        CustomButton.samples.forEach { store.saveCustomButton(it) }
        store.saveDeepLink(DeepLink("Product page", "example://shop/product/42"))
        store.saveDeepLink(DeepLink("Settings", "https://example.com/app/settings"))

        store.addMacroStep(MacroStepType.LAUNCH_APP, "com.example.app")
        store.addMacroStep(MacroStepType.WAIT_ACTIVITY, ".LoginActivity")
        store.addMacroStep(MacroStepType.TAP, "50, 40")
        store.addMacroStep(MacroStepType.DELAY, "500")
        store.saveMacro("Log in")
        store.clearMacroSteps()
        store.addMacroStep(MacroStepType.SWIPE, "50,80,50,20,300")
        store.saveMacro("Scroll feed")
        store.clearMacroSteps()
        store.addMacroStep(MacroStepType.RUN_MACRO, "Log in")
        store.addMacroStep(MacroStepType.WAIT_UI, "Welcome")
        store.addMacroStep(MacroStepType.ASSERT_UI, "Welcome")
        store.addMacroStep(MacroStepType.RUN_MACRO, "Scroll feed")
        store.addMacroStep(MacroStepType.ASSERT_LOG_ABSENT, "FATAL EXCEPTION")
        store.addMacroStep(MacroStepType.SCREENSHOT, "feed")

        seedIos(store)

        val packages = listOf(
            "com.example.app", "com.example.app.debug", "com.example.notes", "com.example.weather",
            "com.example.shop", "com.example.maps", "com.example.music"
        ).map { Package(it) }

        setState(
            store, store.state.copy(
                packageList = packages,
                favoritePackages = packages.take(2),
                selectedPackage = "com.example.app",
                emulatorsList = listOf("Pixel_9_API_36", "Pixel_Tablet_API_35", "Small_Phone_API_30"),
                avdDevices = listOf("pixel_9", "pixel_tablet", "small_phone"),
                systemImages = listOf("system-images;android-36;google_apis;arm64-v8a"),
                deviceInfo = mapOf(
                    serials[0] to DeviceInfo(
                        model = "sdk_gphone64_arm64", androidVersion = "16 (API 36)", resolution = "1080x2400",
                        density = "420", battery = "100%", storage = "4.2 GB free of 8 GB", ip = "10.0.2.16"
                    )
                ),
                scrcpyResolvedPath = "/opt/homebrew/bin/scrcpy",
                shellWorkDir = "/Users/dev/projects/example",
                shellDeviceDir = "/sdcard",
                isShellLoadingZsh = false,
                computerShellHistory = listOf("adb devices -l", "./gradlew installDebug"),
                computerShellOutput = listOf(
                    "$ adb devices -l",
                    "List of devices attached",
                    "emulator-5554          device product:sdk_gphone64_arm64 model:sdk_gphone64_arm64 transport_id:1",
                    "emulator-5556          device product:sdk_gphone64_arm64 model:sdk_gphone64_arm64 transport_id:2",
                    "R5CT00EXAMPLE          device usb:1-1 product:example model:Example_Phone transport_id:3",
                    "$ ./gradlew installDebug",
                    "> Task :app:installDebug",
                    "Installing APK 'app-debug.apk' on 'sdk_gphone64_arm64 - 16' for :app:debug",
                    "Installed on 3 devices.",
                    "BUILD SUCCESSFUL in 6s",
                ),
                environmentVariables = mapOf(
                    "ANDROID_HOME" to "/Users/dev/Library/Android/sdk",
                    "JAVA_HOME" to "/Library/Java/JavaVirtualMachines/jdk-21.jdk/Contents/Home",
                    "SHELL" to "/bin/zsh",
                    "LANG" to "en_US.UTF-8",
                ),
                deviceProps = listOf(
                    "[ro.product.model]: [sdk_gphone64_arm64]",
                    "[ro.product.manufacturer]: [Google]",
                    "[ro.build.version.release]: [16]",
                    "[ro.build.version.sdk]: [36]",
                    "[ro.build.type]: [userdebug]",
                    "[ro.product.cpu.abi]: [arm64-v8a]",
                    "[ro.sf.lcd_density]: [420]",
                    "[persist.sys.locale]: [en-US]",
                    "[persist.sys.timezone]: [Europe/London]",
                    "[ro.debuggable]: [1]",
                ),
                deviceFeatures = listOf(
                    "feature:android.hardware.bluetooth", "feature:android.hardware.camera",
                    "feature:android.hardware.location.gps", "feature:android.hardware.nfc",
                    "feature:android.hardware.wifi", "feature:android.software.webview",
                ),
                permissions = listOf(
                    "android.permission.CAMERA: granted=true",
                    "android.permission.ACCESS_FINE_LOCATION: granted=false",
                    "android.permission.POST_NOTIFICATIONS: granted=true",
                    "android.permission.READ_CONTACTS: granted=false",
                    "android.permission.RECORD_AUDIO: granted=false",
                ),
                files = FileListing(
                    serial = serials[0], path = "/sdcard",
                    entries = listOf(
                        FileEntry("Android", true, false, 4096, "2026-11-28 09:12", "drwxrws---"),
                        FileEntry("DCIM", true, false, 4096, "2026-11-30 18:40", "drwxrws---"),
                        FileEntry("Download", true, false, 4096, "2026-11-29 12:03", "drwxrws---"),
                        FileEntry("Music", true, false, 4096, "2026-11-20 08:00", "drwxrws---"),
                        FileEntry("Pictures", true, false, 4096, "2026-11-30 18:41", "drwxrws---"),
                        FileEntry("example-export.json", false, false, 18_432, "2026-11-30 17:05", "-rw-rw----"),
                        FileEntry("notes-backup.zip", false, false, 2_450_112, "2026-11-27 21:30", "-rw-rw----"),
                        FileEntry("recording.mp4", false, false, 12_582_912, "2026-11-30 18:44", "-rw-rw----"),
                    )
                ),
                perfSamples = perfSamples(),
                logcatLogs = logcat(),
                adbLogs = listOf(
                    "adb devices -l",
                    "adb -s emulator-5554 shell pm list packages -3",
                    "adb -s emulator-5554 shell monkey -p com.example.app -c android.intent.category.LAUNCHER 1",
                    "adb -s emulator-5554 shell am force-stop com.example.app",
                    "adb -s emulator-5554 shell pm clear com.example.app",
                    "adb -s emulator-5554 shell input text \"hello%sworld\"",
                    "adb -s emulator-5554 shell screencap -p /sdcard/snap.png",
                    "adb -s emulator-5554 logcat -v threadtime",
                ),
            )
        )
    }

    private fun seedIos(store: AppStore) {
        val sim = IosTarget(
            "00000000-0000-0000-0000-000000000001", "iPhone 16 Pro", IosTargetKind.SIMULATOR, "Booted",
            "iOS 18.0", runtime = "com.apple.CoreSimulator.SimRuntime.iOS-18-0",
        )
        val sim2 = IosTarget(
            "00000000-0000-0000-0000-000000000003", "iPad Air", IosTargetKind.SIMULATOR, "Shutdown",
            "iOS 18.0", runtime = "com.apple.CoreSimulator.SimRuntime.iOS-18-0",
        )
        val device = IosTarget(
            "00000000-0000-0000-0000-000000000002", "Example iPhone", IosTargetKind.DEVICE, "connected",
            "iOS 18.0", "iPhone15,2", IosConnection.USB,
        )
        val apps = listOf("com.example.app", "com.example.notes", "com.example.shop", "com.example.weather")
            .map { IosApp(it, it.substringAfterLast('.'), "1.0", "1") }
        val logs = listOf(
            "2026-12-01 10:15:01.123 Example[4812:1] Loading feed page=1",
            "2026-12-01 10:15:01.480 Example[4812:1] GET https://api.example.com/v1/feed 200 (184ms)",
            "2026-12-01 10:15:02.456 Example[4812:1] Login succeeded for user=demo",
            "2026-12-01 10:15:03.012 Example[4812:1] Image cache is 92% full, trimming",
            "2026-12-01 10:15:04.907 Example[4812:1] Retrying request attempt=2",
        )
        setState(
            store,
            store.state.copy(
                ios = store.state.ios.copy(
                    targets = listOf(sim, device),
                    simulators = listOf(sim, sim2),
                    selected = listOf(sim.udid),
                    apps = apps,
                    selectedApp = "com.example.app",
                    favoriteApps = listOf("com.example.app"),
                    perfSamples = perfSamples(),
                    logs = logs,
                ),
            )
        )
    }

    private fun perfSamples(): List<PerfSample> = (0 until 60).map { i ->
        val t = i.toDouble()
        PerfSample(
            time = 1_700_000_000_000L + i * 1000L,
            cpuTotal = 32 + 14 * sin(t / 5) + (i % 7),
            appCpu = 14 + 9 * sin(t / 4 + 1) + (i % 3),
            memoryMb = 182 + i * 0.8 + 6 * sin(t / 3),
            jankPercent = 8 + 6 * sin(t / 6 + PI / 3) + (i % 5) * 1.5,
            batteryLevel = 92 - i / 12,
            temperature = 31.5 + i * 0.04,
        )
    }

    private fun logcat(): List<String> {
        val lines = listOf(
            "I ActivityManager: Start proc 4812:com.example.app/u0a190 for top-activity {com.example.app/.MainActivity}",
            "D ExampleApp: onCreate savedInstanceState=null",
            "I ExampleApp: Loading feed page=1",
            "D OkHttp  : --> GET https://api.example.com/v1/feed?page=1",
            "D OkHttp  : <-- 200 OK https://api.example.com/v1/feed?page=1 (184ms)",
            "W ExampleApp: Image cache is 92% full, trimming",
            "I Choreographer: Skipped 31 frames!  The application may be doing too much work on its main thread.",
            "D ExampleApp: Login succeeded for user=demo",
            "I ActivityTaskManager: Displayed com.example.app/.FeedActivity: +412ms",
            "E ExampleApp: Failed to parse price for item 42",
            "E AndroidRuntime: FATAL EXCEPTION: main",
            "E AndroidRuntime: Process: com.example.app, PID: 4812",
            "E AndroidRuntime: java.lang.NumberFormatException: For input string: \"12,99\"",
            "E AndroidRuntime: \tat com.example.app.shop.PriceParser.parse(PriceParser.kt:27)",
            "I ExampleApp: Retrying request attempt=2",
            "V ExampleApp: Scroll position=1280",
        )
        return lines.mapIndexed { i, line ->
            val level = line.substringBefore(' ')
            val rest = line.substringAfter(' ')
            "12-01 10:15:%02d.%03d  4812  48%02d %s %s".format(i * 2 % 60, (i * 137) % 1000, 12 + i % 5, level, rest)
        }
    }

    private companion object {
        val IOS_PAGES = listOf(
            MenuItemId.DEVICES, MenuItemId.EMULATORS, MenuItemId.PACKAGES, MenuItemId.PERMISSIONS,
            MenuItemId.KEYBOARD, MenuItemId.LOGS, MenuItemId.PERFORMANCE, MenuItemId.DEVICE_CONTROLS,
            MenuItemId.SETTINGS,
        )
        const val WIDTH = 1280
        const val HEIGHT = 920
        const val FRAMES = 40
    }
}
