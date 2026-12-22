package org.oddlama.velocity.listeners

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.player.ServerPostConnectEvent
import org.oddlama.velocity.Velocity

/**
 * Tells every backend a multiplexed player connects to who they are.
 *
 * Plugin messages travel over player connections, so an empty backend can only be told once the
 * player themselves is on it.
 *
 * @property velocity plugin instance that knows the multiplexed players.
 */
class ProxyServerPostConnectListener(private val velocity: Velocity) {
    /**
     * Registers the player with the backend they just joined.
     *
     * @param event Velocity event fired once the player is on the backend.
     */
    @Subscribe
    fun serverPostConnect(event: ServerPostConnectEvent) {
        val message = velocity.multiplexMessage(event.player.uniqueId) ?: return
        event.player.currentServer.ifPresent { it.sendPluginMessage(Velocity.CHANNEL, message) }
    }
}
