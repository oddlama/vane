package org.oddlama.vane.proxycore.util

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Checks whether servers accept TCP connections.
 *
 * @property connect tries to connect to an address and returns whether that worked.
 */
class OnlineProbe(private val connect: (InetSocketAddress) -> Boolean = ::canConnect) {
    /** Outcome of a check, [at] from [System.nanoTime]. */
    private class Result(val online: Boolean, val at: Long)

    private val results = ConcurrentHashMap<InetSocketAddress, Result>()

    /** Checks [address] now. */
    fun check(address: InetSocketAddress): Boolean = connect(address)

    /**
     * Returns the outcome of the last check of [address], repeating it once it is older than
     * [MAX_AGE_MS]. Simultaneous callers share one check, so unauthenticated requests such as
     * server list pings cannot cause a flood of connections.
     */
    fun recent(address: InetSocketAddress): Boolean =
        results.compute(address) { _, last ->
            if (last != null && System.nanoTime() - last.at < TimeUnit.MILLISECONDS.toNanos(MAX_AGE_MS)) last
            else Result(connect(address), System.nanoTime())
        }!!.online

    companion object {
        /** Milliseconds a server has to accept the connection. */
        const val CONNECT_TIMEOUT_MS = 2_000

        /** Milliseconds [recent] reuses an outcome. */
        const val MAX_AGE_MS = 3_000L

        private fun canConnect(address: InetSocketAddress): Boolean = try {
            // Resolves the name again, since the server's address may have changed.
            Socket().use { it.connect(InetSocketAddress(address.hostString, address.port), CONNECT_TIMEOUT_MS) }
            true
        } catch (_: IOException) {
            // Server not up or not reachable
            false
        }
    }
}
