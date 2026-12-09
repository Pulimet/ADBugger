package model.ios

import model.ScreenSize
import store.Status
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IosWdaTest {
    private fun resource(name: String) = javaClass.getResource("/ios/$name")!!.readText()

    @Test
    fun profileExpiryParsesTheFixtureAndWarns() {
        val expiry = WdaParsers.profileExpiry(resource("mobileprovision.plist").lines())
        assertEquals(Instant.parse("2026-12-08T10:00:00Z"), expiry)
        assertEquals("Signing expires in 1 day(s), rebuild soon", WdaParsers.expiryMessage(expiry, Instant.parse("2026-12-07T09:00:00Z")))
        assertEquals("Signing expired, rebuild WebDriverAgent", WdaParsers.expiryMessage(expiry, Instant.parse("2026-12-09T00:00:00Z")))
        assertTrue(WdaParsers.expiryMessage(expiry, Instant.parse("2026-12-01T10:00:00Z")).startsWith("Signing valid"))
        assertNull(WdaParsers.profileExpiry(listOf("nothing")))
    }

    @Test
    fun signingIdentitiesAreReadFromSecurityOutput() {
        val lines = listOf(
            "  1) AAAA1111 \"Apple Development: Jane Doe (ABCDE12345)\"",
            "  2) BBBB2222 \"Apple Development: Jane Doe (ABCDE12345)\"",
            "  3) CCCC3333 \"Some Certificate\"",
            "     2 valid identities found",
        )
        assertEquals(listOf(SigningIdentity("Apple Development: Jane Doe (ABCDE12345)", "ABCDE12345")), WdaParsers.signingIdentities(lines))
    }

    @Test
    fun developerModeComesFromDeviceDetails() {
        assertEquals(Status.OK, WdaParsers.developerMode(listOf("""{"developerModeStatus": "enabled"}""")))
        assertEquals(Status.FAIL, WdaParsers.developerMode(listOf("""{"developerModeStatus" : "disabled"}""")))
        assertEquals(Status.UNKNOWN, WdaParsers.developerMode(listOf("{}")))
    }

    @Test
    fun routingTable() {
        assertEquals(IosInputRoute.AXE, IosInputRouting.route(isSimulator = true, wdaReady = false))
        assertEquals(IosInputRoute.AXE, IosInputRouting.route(isSimulator = true, wdaReady = true))
        assertEquals(IosInputRoute.WDA, IosInputRouting.route(isSimulator = false, wdaReady = true))
        assertEquals(IosInputRoute.DISABLED, IosInputRouting.route(isSimulator = false, wdaReady = false))
    }

    @Test
    fun coordinatesScale() {
        assertEquals(197 to 426, WdaCoordinates.viewToPoints(100f, 200f, 200f, 400f, ScreenSize(393, 852)))
        assertEquals(393 to 0, WdaCoordinates.viewToPoints(500f, -5f, 200f, 400f, ScreenSize(393, 852)))
        assertEquals(393, WdaCoordinates.pixelsToPoints(1179, 3.0))
    }

    @Test
    fun requestBodies() {
        assertEquals("""{"value":["h","i"]}""", WdaRequests.keys("hi"))
        assertEquals("""{"x":10,"y":20}""", WdaRequests.tap(10, 20))
        assertEquals("""{"fromX":1,"fromY":2,"toX":3,"toY":4,"duration":0.25}""", WdaRequests.drag(1, 2, 3, 4, 250))
        assertEquals("""{"name":"home"}""", WdaRequests.pressButton("home"))
        assertEquals("""{"content":"aGk=","contentType":"plaintext"}""", WdaRequests.setPasteboard("hi"))
        assertEquals("""{"capabilities":{"alwaysMatch":{"bundleId":"com.example.app"}}}""", WdaRequests.session("com.example.app"))
    }

    @Test
    fun keysMapToCharacters() {
        assertEquals("\n", WdaKeys.forHid(IosKeys.ENTER))
        assertNull(WdaKeys.forHid(IosKeys.UP))
    }

    @Test
    fun axeCommandsBecomeWdaActions() {
        assertEquals(WdaAction.Type("it's"), WdaAction.fromAxe("axe type 'it'\\''s' --udid 'ABC'"))
        assertEquals(WdaAction.Button("home"), WdaAction.fromAxe("axe button home --udid 'ABC'"))
        assertEquals(WdaAction.Key(40), WdaAction.fromAxe("axe key 40 --udid 'ABC'"))
        assertNull(WdaAction.fromAxe("axe tap -x 1 -y 2 --udid 'ABC'"))
    }

    @Test
    fun gestures() {
        assertTrue(MirrorGesture.classify(10f, 10f, 12f, 11f, 100) is MirrorGesture.Tap)
        assertTrue(MirrorGesture.classify(10f, 10f, 10f, 10f, 900) is MirrorGesture.LongPress)
        val swipe = MirrorGesture.classify(10f, 10f, 10f, 200f, 5) as MirrorGesture.Swipe
        assertEquals(80, swipe.durationMs)
        val scroll = MirrorGesture.scroll(50f, 100f, 1f, 400f)
        assertTrue(scroll.y2 < scroll.y1)
    }

    @Test
    fun mjpegParserReadsMultipartAndSkipsGarbage() {
        val a = byteArrayOf(1, 2, 3)
        val b = byteArrayOf(9, 8, 7, 6)
        val stream = ByteArrayOutputStream().apply {
            write("--BoundaryString\r\nContent-type: image/jpeg\r\nContent-Length: 3\r\n\r\n".toByteArray())
            write(a)
            write("\r\n--BoundaryString\r\nContent-type: image/jpeg\r\nContent-Length: 4\r\n\r\n".toByteArray())
            write(b)
            write("\r\n".toByteArray())
        }.toByteArray()
        val frames = mutableListOf<List<Byte>>()
        MjpegParser.read(ByteArrayInputStream(stream)) { frames += it.toList(); true }
        assertEquals(listOf(a.toList(), b.toList()), frames)
    }

    @Test
    fun uiNodesParseFromBothSources() {
        val wda = assertNotNull(UiNodeParser.fromWda(resource("wda_source.json")))
        assertEquals("Application", wda.type)
        assertEquals(2, wda.children.size)
        assertEquals("login", wda.children[0].identifier)
        assertEquals(1, UiNodeMatcher.find(wda, "log in").size)
        assertEquals(1, UiNodeMatcher.find(wda, "TextField").size)
        assertEquals(197, wda.children[0].centerX)

        val axe = assertNotNull(UiNodeParser.fromAxe(resource("axe_describe_ui.json").lines()))
        assertEquals("login", axe.children[0].identifier)
        assertTrue(UiNodeMatcher.contains(axe, "login"))
        assertTrue(!UiNodeMatcher.contains(axe, "Button"))
        assertTrue(UiNodeMatcher.contains(axe, "Button", includeType = true))
    }

    @Test
    fun freePortsAreDistinct() {
        assertEquals(listOf(1, 2), WdaPorts.free(2, iterator { yieldAll(listOf(1, 1, 2)) }.let { it::next }))
        val real = WdaPorts.free(2)
        assertEquals(2, real.toSet().size)
    }
}
