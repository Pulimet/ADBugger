package terminal.ios

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WdaClientTest {
    private val requests = mutableListOf<String>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            val body = ex.requestBody.readBytes().decodeToString()
            requests += "${ex.requestMethod} ${ex.requestURI} $body"
            val path = ex.requestURI.path
            val (code, response) = when {
                path == "/status" -> 200 to """{"value":{"ready":true}}"""
                path == "/session" -> 200 to """{"value":{"sessionId":"S1","capabilities":{}},"sessionId":"S1"}"""
                path.endsWith("/window/size") -> 200 to """{"value":{"width":393,"height":852}}"""
                path.endsWith("/wda/screen") -> 200 to """{"value":{"scale":3}}"""
                path.endsWith("/wda/getPasteboard") -> 200 to """{"value":"aGk="}"""
                path.endsWith("/alert/text") -> 404 to """{"value":{"error":"no such alert","message":"no alert"}}"""
                path.endsWith("/element") -> 200 to """{"value":{"element-6066-11e4-a52e-4f735466cecf":"E1"}}"""
                path == "/source" -> 200 to """{"value":{"type":"XCUIElementTypeApplication","label":"App","children":[]}}"""
                path.endsWith("/wda/pressButton") -> 500 to """{"value":{"message":"exploded"}}"""
                else -> 200 to """{"value":null}"""
            }
            val bytes = response.toByteArray()
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val echoed = mutableListOf<String>()
    private val client = WdaClient("http://127.0.0.1:${server.address.port}", { echoed += it }, retries = 0)

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun sessionSizeScaleAndInput() = runBlocking {
        assertTrue(client.isUp())
        assertEquals("S1", client.createSession())
        assertEquals(393, client.windowSize().width)
        assertEquals(3.0, client.screenScale())
        client.tap(10, 20)
        client.swipe(1, 2, 3, 4, 500)
        client.keys("a")
        assertEquals("hi", client.getPasteboard())
        assertTrue(requests.contains("POST /session/S1/wda/tap/0 {\"x\":10,\"y\":20}"))
        assertTrue(requests.any { it.startsWith("POST /session/S1/wda/dragfromtoforduration") && it.contains("\"duration\":0.5") })
        assertTrue(echoed.contains("WDA POST /session/S1/wda/tap/0"))
    }

    @Test
    fun alertsElementsAndSource() = runBlocking {
        client.createSession()
        assertEquals(null, client.alertText())
        assertEquals("E1", client.findElement("Log in"))
        assertEquals("App", assertNotNull(client.source()).label)
    }

    @Test
    fun callsNeedASessionAndErrorsCarryTheMessage() {
        runBlocking {
            assertFailsWith<WdaException> { client.tap(1, 1) }
            client.createSession()
            val e = assertFailsWith<WdaException> { client.pressButton("boom") }
            assertTrue(e.message!!.contains("HTTP") || e.message!!.contains("exploded"))
        }
    }

    @Test
    fun unreachableRunnerIsNotUp() = runBlocking {
        val down = WdaClient("http://127.0.0.1:1", retries = 0)
        assertEquals(false, down.isUp())
    }
}
