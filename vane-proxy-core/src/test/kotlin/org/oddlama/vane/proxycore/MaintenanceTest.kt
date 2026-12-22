package org.oddlama.vane.proxycore

import org.oddlama.vane.proxycore.log.IVaneLogger
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import java.lang.reflect.Proxy as JavaProxy

class MaintenanceTest {
    private val admin = UUID.randomUUID()
    private val guest = UUID.randomUUID()
    private val kicked = mutableListOf<UUID>()

    private val plugin = object : VaneProxyPlugin() {}.apply {
        logger = fake<IVaneLogger> { _, _ -> null }
        server = fake<ProxyServer> { method, args ->
            when (method) {
                "getPlayers" -> mutableListOf(player(admin), player(guest))
                "hasPermission" -> args[0] == admin && Maintenance.BYPASS_PERMISSION in (args[1] as Array<*>)
                else -> null
            }
        }
    }

    /** Implements an interface by passing method names and arguments to [handler]. */
    private inline fun <reified T> fake(crossinline handler: (String, Array<out Any?>) -> Any?): T =
        JavaProxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            handler(method.name, args ?: emptyArray())
        } as T

    private fun player(id: UUID) = fake<ProxyPlayer> { method, _ ->
        when (method) {
            "getUniqueId" -> id
            "disconnect" -> { kicked += id; null }
            else -> null
        }
    }

    /** A player who is logging in, so the proxy does not know them yet. */
    private fun connection(vararg granted: String) = fake<ProxyPendingConnection> { method, args ->
        if (method == "hasPermission") (args[1] as Array<*>).any { it in granted } else null
    }

    @Test
    fun `enabling maintenance keeps players with the bypass permission`() {
        plugin.maintenance.enable()
        assertEquals(listOf(guest), kicked)
    }

    @Test
    fun `only connections with the bypass permission can join during maintenance`() {
        assertTrue(plugin.canJoinMaintenance(connection()))
        plugin.maintenance.enable()
        assertTrue(plugin.canJoinMaintenance(connection(Maintenance.BYPASS_PERMISSION)))
        assertFalse(plugin.canJoinMaintenance(connection("vane_proxy.commands.maintenance")))
    }
}
