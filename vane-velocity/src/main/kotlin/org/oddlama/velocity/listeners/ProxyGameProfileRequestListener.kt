package org.oddlama.velocity.listeners

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.player.GameProfileRequestEvent
import com.velocitypowered.api.util.GameProfile
import org.oddlama.velocity.Util.getServerForHost
import org.oddlama.velocity.Velocity
import org.oddlama.velocity.compat.VelocityCompatServerInfo
import java.util.logging.Level

/**
 * Finalizes multiplexed authentication by rewriting game profiles after pre-login.
 *
 * @property velocity plugin instance used for config and multiplex state access.
 */
class ProxyGameProfileRequestListener(private val velocity: Velocity) {
    /**
     * Rewrites a game profile when the connection belongs to a pending multiplexed login.
     *
     * @param event Velocity game profile request event.
     */
    @Subscribe(priority = 0)
    fun gameProfileRequest(event: GameProfileRequestEvent) {
        // ======= Check we even have a valid pending login =======

        val virtualHost = event.connection.virtualHost.orElse(null) ?: return

        if (velocity.config.getMultiplexerForPort(virtualHost.port) == null) return

        val pendingMultiplexerLogins = velocity.pendingMultiplexerLogins
        if (pendingMultiplexerLogins.isEmpty()) return

        // ====================== End check ======================
        val profile = event.gameProfile
        val targetUuid = profile.id

        val player = pendingMultiplexerLogins.remove(targetUuid)
        if (player == null) {
            // We somehow have a multiplexer connection, but it wasn't registered in
            // `pendingMultiplexerLogins`
            // Not much to do here; the event isn't cancellable
            velocity.getLogger().log(Level.WARNING, "Unregistered multiplexer connection managed to get through!")
            return
        }

        val tamperedProfile = GameProfile(player.newUuid, player.newName, profile.properties)
        event.gameProfile = tamperedProfile

        // Backends are told once the player is connected to them, see ProxyServerPostConnectListener. When
        // someone else is already on the first one, tell it now, so the name is right in the join message.
        velocity.multiplexedPlayers[player.newUuid] = player
        val message = velocity.multiplexMessage(player.newUuid)
        if (message != null) {
            VelocityCompatServerInfo(getServerForHost(velocity.rawProxy, virtualHost)).sendData(message)
        }

        // Now we can finally put our player in `multiplexed_uuids` :)
        velocity.multiplexedUuids[player.newUuid] = player.originalUuid
    }
}
