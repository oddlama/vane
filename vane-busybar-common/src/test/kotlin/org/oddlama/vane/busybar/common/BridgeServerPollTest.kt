package org.oddlama.vane.busybar.common

import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BridgeServerPollTest {
    private val player = UUID.randomUUID()
    private val bridges = ConcurrentHashMap<UUID, Int>()

    private val host = object : BridgeServer.Host {
        override fun playerForToken(token: String) = if (token == TOKEN) player else null
        override fun snapshot(player: UUID) = JSONObject().put("players", 1)
        override fun request(player: UUID, request: JSONObject) = 202
        override fun onBridgesChanged(player: UUID, count: Int) {
            bridges[player] = count
        }
    }

    private val server = BridgeServer(host, Heads()) { _, _, _ -> }
    private val http = HttpClient.newHttpClient()
    private lateinit var base: String

    @BeforeTest
    fun start() {
        server.start(InetSocketAddress("127.0.0.1", 0), null)
        base = "http://127.0.0.1:${server.boundPort()}"
    }

    @AfterTest
    fun stop() = server.stop()

    private fun poll(query: String, token: String = TOKEN): HttpResponse<String> =
        http.send(
            HttpRequest.newBuilder(URI("$base/events?$query")).header("Authorization", "Bearer $token").build(),
            HttpResponse.BodyHandlers.ofString()
        )

    private fun HttpResponse<String>.session() = headers().firstValue(BridgeServer.SESSION_HEADER).orElse(null)

    @Test
    fun `first poll starts a session with a snapshot`() {
        val response = poll("poll=0")
        assertEquals(200, response.statusCode())
        assertNotNull(response.session())
        assertTrue("event: snapshot" in response.body())
        assertEquals(1, bridges[player])
    }

    @Test
    fun `later polls of the session get only new events`() {
        val session = poll("poll=0").session()
        server.emit("player.join", JSONObject().put("name", "Alex")) { true }
        server.emit("player.quit", JSONObject().put("name", "Alex")) { true }

        val response = poll("poll=0&session=$session")
        assertEquals(session, response.session())
        assertFalse("snapshot" in response.body())
        assertTrue(response.body().indexOf("event: player.join") < response.body().indexOf("event: player.quit"))
        assertEquals("", poll("poll=0&session=$session").body())
    }

    @Test
    fun `an idle poll waits for the next event`() {
        val session = poll("poll=0").session()
        Thread.ofVirtual().start {
            Thread.sleep(300)
            server.emit("server.tps", JSONObject().put("tps", 20)) { true }
        }
        val started = System.nanoTime()
        val response = poll("poll=5&session=$session")
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("event: server.tps" in response.body())
        assertTrue(elapsedMs in 200..4000, "answered after $elapsedMs ms")
    }

    @Test
    fun `an unknown session starts a new one with a snapshot`() {
        val response = poll("poll=0&session=nonsense")
        assertNotEquals("nonsense", response.session())
        assertTrue("event: snapshot" in response.body())
    }

    @Test
    fun `a session belongs to the token that started it`() {
        val session = poll("poll=0").session()
        assertEquals(401, poll("poll=0&session=$session", token = "other").statusCode())
    }

    @Test
    fun `disconnect delivers what is queued, then ends the session`() {
        val session = poll("poll=0").session()
        server.emit("server.stop", JSONObject()) { true }
        server.disconnect(player)

        val last = poll("poll=0&session=$session")
        assertTrue("event: server.stop" in last.body())
        assertEquals(0, bridges[player])
        assertTrue("event: snapshot" in poll("poll=0&session=$session").body())
    }

    @Test
    fun `a bad poll value is refused`() {
        assertEquals(400, poll("poll=soon").statusCode())
    }

    @Test
    fun `a new session replaces the oldest one of a player with too many`() {
        val opened = List(BridgeServer.MAX_BRIDGES_PER_PLAYER + 1) { poll("poll=0").session() }
        assertEquals(BridgeServer.MAX_BRIDGES_PER_PLAYER, server.connectedCount(player))
        assertEquals(opened.last(), poll("poll=0&session=${opened.last()}").session())
        assertNotEquals(opened.first(), poll("poll=0&session=${opened.first()}").session())
    }

    @Test
    fun `streams beyond the limit are refused`() {
        val request = HttpRequest.newBuilder(URI("$base/events")).header("Authorization", "Bearer $TOKEN").build()
        val open = List(BridgeServer.MAX_BRIDGES_PER_PLAYER) {
            http.send(request, HttpResponse.BodyHandlers.ofInputStream())
        }
        try {
            assertTrue(open.all { it.statusCode() == 200 })
            assertEquals(429, http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode())
            assertEquals(429, poll("poll=0").statusCode())
            assertEquals(BridgeServer.MAX_BRIDGES_PER_PLAYER, server.connectedCount(player))
        } finally {
            open.forEach { it.body().close() }
        }
    }

    @Test
    fun `parses query strings`() {
        assertEquals(mapOf("poll" to "3", "session" to "a b"), BridgeServer.parseQuery("poll=3&session=a%20b&poll=9"))
        assertEquals(mapOf("poll" to ""), BridgeServer.parseQuery("poll"))
        assertEquals(emptyMap(), BridgeServer.parseQuery(null))
    }

    private companion object {
        const val TOKEN = "secret-token"
    }
}
