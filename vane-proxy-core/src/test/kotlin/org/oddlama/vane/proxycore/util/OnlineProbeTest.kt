package org.oddlama.vane.proxycore.util

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnlineProbeTest {
    private val address = InetSocketAddress("127.0.0.1", 25565)

    @Test
    fun `simultaneous callers share one connection`() {
        val connections = AtomicInteger()
        val probe = OnlineProbe {
            Thread.sleep(100)
            connections.incrementAndGet()
            true
        }
        val online = AtomicInteger()
        List(20) { Thread.ofVirtual().start { if (probe.recent(address)) online.incrementAndGet() } }.forEach(Thread::join)
        assertEquals(20, online.get())
        assertEquals(1, connections.get())
    }

    @Test
    fun `check always connects`() {
        val connections = AtomicInteger()
        val probe = OnlineProbe { connections.incrementAndGet() > 1 }
        assertFalse(probe.recent(address))
        assertTrue(probe.check(address))
        assertEquals(2, connections.get())
    }

    @Test
    fun `tells listening ports from closed ones`() {
        val probe = OnlineProbe()
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val listening = InetSocketAddress(server.inetAddress, server.localPort)
        server.use { assertTrue(probe.check(listening)) }
        assertFalse(probe.check(listening))
    }
}
