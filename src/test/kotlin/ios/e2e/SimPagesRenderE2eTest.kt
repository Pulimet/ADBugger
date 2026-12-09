package ios.e2e

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import ios.e2e.E2e.check
import ios.e2e.E2e.expect
import ios.e2e.E2e.store
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import model.Platform
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Bitmap
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestInstance
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import pref.Pref
import ui.Content
import ui.navigation.sidebar.IosPages
import ui.navigation.sidebar.MenuItemId
import ui.navigation.sidebar.SideBar
import ui.navigation.topbar.TopBar
import ui.theme.AppTheme
import ui.theme.MyColors
import java.io.File
import java.util.concurrent.Executors

/** Step 39 (last item): renders every iOS page headlessly against the live E2E simulator and checks the result. */
@Tag("ios-e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SimPagesRenderE2eTest {
    private val renderThread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val shots = File(E2e.outDir, "pages").also { it.mkdirs() }

    @BeforeAll
    fun setup() {
        E2e.requireSimulator()
        E2e.requireAxe()
        ImageComposeScene(1, 1).close()
        E2e.prepareStore()
        E2e.installFixture()
        store.filesDir = File(E2e.outDir, "files")
        E2e.selectFixture()
        E2e.launchFixture()
        store.setPlatform(Platform.IOS)
        startKoin { modules(module { single { store } }) }
        store.refreshIosSimulators()
        store.loadIosPrivacyServices()
        store.loadIosAppData()
        store.loadIosInfo(store.infoIosTarget!!)
        store.iosControls!!.openFiles(model.ios.IosFileMode.SIM_APP, "Documents")
        store.loadIosUiTree()
        store.galleryDir = File(E2e.outDir, "gallery").also { it.deleteRecursively(); it.mkdirs() }
        store.onIosSnapshot()
        store.startIosPerf()
        store.startStopIosLogs(model.ios.IosLogLevel.DEFAULT, "", "", "", false)
        Thread.sleep(8000)
    }

    @AfterAll
    fun teardown() {
        store.stopIosPerf()
        store.iosDiagnostics?.stopLogs()
        stopKoin()
        renderThread.close()
    }

    private fun render(page: MenuItemId): Image {
        Pref.prefs.put("SideMenuSelectedPage", page.name)
        store.showPage(page)
        return runBlocking(renderThread) {
            val scene = ImageComposeScene(1280, 920, Density(1f), coroutineContext = renderThread) {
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
            repeat(40) { i ->
                Snapshot.sendApplyNotifications()
                image = scene.render(i * 50_000_000L)
                delay(10)
            }
            scene.close()
            image!!
        }
    }

    /** Share of pixels that differ from the most common colour. A blank or crashed page is close to zero. */
    private fun contentShare(image: Image): Double {
        val bitmap = Bitmap.makeFromImage(image)
        val counts = HashMap<Int, Int>()
        val step = 4
        var total = 0
        for (y in 0 until bitmap.height step step) for (x in 0 until bitmap.width step step) {
            counts.merge(bitmap.getColor(x, y), 1, Int::plus)
            total++
        }
        return 1.0 - counts.values.max().toDouble() / total
    }

    @TestFactory
    fun everyIosPageRenders(): List<DynamicTest> = MenuItemId.entries.filter { it in IosPages.enabled }.map { page ->
        DynamicTest.dynamicTest(page.name) {
            check("R-${page.name}", "Render ${page.name} page", "Render with live data and look at the command log", "Image has content and no new failure is logged") {
                val before = E2e.appLogs().size
                val image = render(page)
                val file = File(shots, "${page.name.lowercase()}.png")
                file.writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                val share = contentShare(image)
                expect(share > 0.08) { "page looks empty: content share %.3f".format(share) }
                val errors = E2e.appLogs().drop(before).filter { it.contains("failed", true) || it.contains("Error:") || it.contains("Exception") }
                expect(errors.isEmpty()) { "errors while rendering: $errors" }
                "content share %.2f, ${file.length() / 1024} KB".format(share)
            }
        }
    }

    @TestFactory
    fun liveDataIsLoaded(): List<DynamicTest> = listOf(
        "targets" to { store.state.ios.targets.isNotEmpty() },
        "simulators" to { store.state.ios.simulators.isNotEmpty() },
        "apps" to { store.state.ios.apps.isNotEmpty() },
        "device info" to { store.state.ios.info.values.any { it.properties.isNotEmpty() } },
        "privacy services" to { store.state.ios.privacyServices.isNotEmpty() },
        "app data" to { store.state.ios.appFiles.isNotEmpty() },
        "files" to { store.state.ios.files.entries.isNotEmpty() },
        "perf samples" to { store.state.ios.perfSamples.size >= 2 },
        "log lines" to { store.state.ios.logs.isNotEmpty() },
        "ui tree" to { store.state.ios.uiTree != null },
    ).map { (name, ok) ->
        DynamicTest.dynamicTest(name) {
            check("R-data-$name", "Live data: $name", "Load through the store", "Not an empty state") {
                expect(E2e.eventually(15_000, condition = ok)) { "empty: $name" }
                name
            }
        }
    }
}
