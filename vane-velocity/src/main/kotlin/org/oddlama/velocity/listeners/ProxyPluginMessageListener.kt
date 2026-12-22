package org.oddlama.velocity.listeners

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.PluginMessageEvent
import org.oddlama.velocity.Velocity

/**
 * Keeps the auth multiplex channel private to the proxy.
 *
 * Backends trust every message on [Velocity.CHANNEL], and Velocity forwards plugin messages by
 * default, so without this a client could register arbitrary multiplexed identities.
 */
class ProxyPluginMessageListener {
    /**
     * Drops messages on the auth multiplex channel, whichever side sent them. The proxy's own
     * messages are written to the backend directly and do not raise this event.
     *
     * @param event Velocity plugin message event.
     */
    @Subscribe
    fun pluginMessage(event: PluginMessageEvent) {
        if (event.identifier == Velocity.CHANNEL) {
            event.result = PluginMessageEvent.ForwardResult.handled()
        }
    }
}
