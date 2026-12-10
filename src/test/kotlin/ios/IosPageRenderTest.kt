package ios

import androidx.compose.foundation.background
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
import model.Platform
import model.PerfSample
import model.ios.IosApp
import model.ios.IosConnection
import model.ios.IosTarget
import model.ios.IosTargetKind
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import pref.Pref
import store.AppStore
import terminal.Terminal
import ui.Content
import ui.navigation.sidebar.IosPages
import ui.navigation.sidebar.MenuItemId
import ui.navigation.sidebar.SideBar
import ui.navigation.topbar.TopBar
import ui.theme.AppTheme
import ui.theme.MyColors
import java.io.File
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders every iOS page headlessly with placeholder data, in both themes and with the sidebar expanded and
 * collapsed. Set IOS_UI_OUT to a folder to also keep the PNGs for the UI validation report.
 */
class IosPageRenderTest {
    // Compose needs layout, draw and state observation on one thread
    private val renderThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val outDir = System.getenv("IOS_UI_OUT")?.let(::File)

    @Test
    fun everyIosPageRendersInBothThemesAndSidebarStates() {
        ImageComposeScene(1, 1).close()
        Pref.prefs.clear()
        val store = AppStore(mockk<Terminal>(relaxed = true), TestScope()) { mockk(relaxed = true) }
        startKoin { modules(module { single { store } }) }
        try {
            seed(store)
            outDir?.mkdirs()
            for (light in listOf(false, true)) for (collapsed in listOf(false, true)) {
                MyColors.isLight = light
                Pref.prefs.putBoolean("isSideBarCollapsed", collapsed)
                IosPages.enabled.forEach { page ->
                    val image = render(store, page)
                    val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
                    assertTrue(distinctColors(image) > MIN_COLORS, "$page is blank (light=$light, collapsed=$collapsed)")
                    outDir?.let {
                        File(it, "${page.name.lowercase()}-${if (light) "light" else "dark"}-${if (collapsed) "collapsed" else "expanded"}.png")
                            .writeBytes(png)
                    }
                }
            }
        } finally {
            MyColors.isLight = false
            stopKoin()
            renderThread.close()
        }
    }

    @Test
    fun everyAndroidOnlyPageIsHiddenInIosMode() {
        val hidden = MenuItemId.entries.filterNot { it.supportedOn(Platform.IOS) }
        assertTrue(hidden.isEmpty() || hidden.none { it in IosPages.enabled })
        assertTrue(MenuItemId.entries.all { it.supportedOn(Platform.ANDROID) })
    }

    private fun distinctColors(image: Image): Int {
        val bitmap = org.jetbrains.skia.Bitmap.makeFromImage(image)
        val seen = HashSet<Int>()
        for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) {
            seen.add(bitmap.getColor(x, y))
            if (seen.size > MIN_COLORS) return seen.size
        }
        return seen.size
    }

    private fun render(store: AppStore, page: MenuItemId): Image {
        Pref.prefs.put("SideMenuSelectedPage", page.name)
        store.showPage(page)
        return runBlocking(renderThread) {
        val scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f), coroutineContext = renderThread) {
            AppTheme {
                Column(Modifier.fillMaxSize().background(MyColors.bgDeep)) {
                    TopBar()
                    Row {
                        SideBar()
                        Content()
                    }
                }
            }
        }
        var image: Image? = null
        repeat(FRAMES) { i ->
            Snapshot.sendApplyNotifications()
            image = scene.render(i * 50_000_000L)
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
        val sim = IosTarget(
            "00000000-0000-0000-0000-000000000001", "iPhone 16 Pro", IosTargetKind.SIMULATOR, "Booted",
            "iOS 18.0", runtime = "com.apple.CoreSimulator.SimRuntime.iOS-18-0",
        )
        val device = IosTarget(
            "00000000-0000-0000-0000-000000000002", "Example iPhone", IosTargetKind.DEVICE, "connected",
            "iOS 18.0", "iPhone15,2", IosConnection.USB,
        )
        val apps = listOf("com.example.app", "com.example.notes", "com.example.shop")
            .map { IosApp(it, it.substringAfterLast('.'), "1.0", "1") }
        val samples = (0 until 30).map { i ->
            PerfSample(1_700_000_000_000L + i * 1000L, 20.0 + i % 9, 10.0 + i % 4, 150.0 + i, 5.0 + i % 6, 90, 31.0)
        }
        setState(
            store,
            store.state.copy(
                platform = Platform.IOS,
                ios = store.state.ios.copy(
                    targets = listOf(sim, device),
                    simulators = listOf(sim),
                    selected = listOf(sim.udid),
                    apps = apps,
                    selectedApp = "com.example.app",
                    favoriteApps = listOf("com.example.app"),
                    perfSamples = samples,
                    logs = listOf(
                        "2026-12-01 10:15:01.123 Example[4812:1] Loading feed page=1",
                        "2026-12-01 10:15:02.456 Example[4812:1] Login succeeded for user=demo",
                    ),
                ),
            )
        )
    }

    private companion object {
        const val WIDTH = 1280
        const val HEIGHT = 920
        const val FRAMES = 12
        const val MIN_COLORS = 8
    }
}
