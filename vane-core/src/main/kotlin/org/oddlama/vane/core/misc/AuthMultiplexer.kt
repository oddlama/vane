package org.oddlama.vane.core.misc

import com.destroystokyo.paper.profile.ProfileProperty
import io.papermc.paper.configuration.GlobalConfiguration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.messaging.PluginMessageListener
import org.oddlama.vane.annotation.persistent.Persistent
import org.oddlama.vane.core.Core
import org.oddlama.vane.core.Listener
import org.oddlama.vane.core.module.Context
import org.oddlama.vane.util.Resolve.resolveSkin
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.URISyntaxException
import java.util.*
import java.util.logging.Level

/**
 * Synchronizes multiplexed authentication identities and skins from proxy messages.
 *
 * @param context listener context.
 */
class AuthMultiplexer(context: Context<Core?>?) : Listener<Core?>(context), PluginMessageListener {
    /** Mapping from multiplexed UUID to original player UUID. */
    @Persistent
    var storageAuthMultiplex: MutableMap<UUID?, UUID?> = mutableMapOf()

    /** Mapping from multiplexed UUID to multiplex slot identifier. */
    @Persistent
    var storageAuthMultiplexerId: MutableMap<UUID?, Int?> = mutableMapOf()

    /** Names of original players as last reported by the proxy, by their UUID. */
    private val originalNames = mutableMapOf<UUID, String>()

    /** Whether a refused message was reported already. */
    private var warnedRejected = false

    /** Registers incoming plugin message channel. */
    override fun onEnable() {
        super.onEnable()
        try {
            module!!.server.messenger.registerIncomingPluginChannel(module!!, CHANNEL_AUTH_MULTIPLEX, this)
        } catch (e: IllegalArgumentException) {
            // Thrown both for an invalid channel name and for a duplicate registration (e.g. on reload)
            module!!.log.warning("AuthMultiplexer: could not register incoming channel '$CHANNEL_AUTH_MULTIPLEX': ${e.message}")
        }
    }

    /** Unregisters incoming plugin message channel. */
    override fun onDisable() {
        super.onDisable()
        try {
            module!!.server.messenger.unregisterIncomingPluginChannel(module!!, CHANNEL_AUTH_MULTIPLEX, this)
        } catch (e: Exception) {
            // Ignore issues during unregister to avoid noisy stack traces on shutdown
            module!!.log.fine("AuthMultiplexer: could not unregister incoming channel '$CHANNEL_AUTH_MULTIPLEX': ${e.message}")
        }
    }

    /** Resolves display name for a multiplexed player UUID. */
    @Synchronized
    fun authMultiplexPlayerName(uuid: UUID?): String? {
        val originalPlayerId = storageAuthMultiplex[uuid] ?: return null
        val multiplexerId = storageAuthMultiplexerId[uuid] ?: return null
        // This server only knows the name if the original player was here before.
        val name = module!!.server.getOfflinePlayer(originalPlayerId).name ?: originalNames[originalPlayerId] ?: return null
        return "§7[$multiplexerId]§r $name"
    }

    /** Applies multiplexed display name and skin to a player if mapping exists. */
    private fun tryInitMultiplexedPlayerName(player: Player) {
        val id = player.uniqueId
        val displayName = authMultiplexPlayerName(id) ?: return

        module!!.log.info("[multiplex] Init player '$displayName' for registered auth multiplexed player {$id, ${player.name}}")

        val displayNameComponent = LegacyComponentSerializer.legacySection().deserialize(displayName)
        player.displayName(displayNameComponent)
        player.playerListName(displayNameComponent)

        val originalPlayerId = storageAuthMultiplex[id]
        (val texture, val signature) = try {
            resolveSkin(originalPlayerId)
        } catch (e: IOException) {
            module!!.log.log(Level.WARNING, "Failed to resolve skin for uuid '$id'", e)
            return
        } catch (e: URISyntaxException) {
            module!!.log.log(Level.WARNING, "Failed to resolve skin for uuid '$id'", e)
            return
        }

        player.playerProfile = player.playerProfile.also {
            it.setProperty(ProfileProperty("textures", texture!!, signature))
        }
    }

    /** Applies multiplexed profile state on join. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        tryInitMultiplexedPlayerName(event.player)
    }

    /** Secret shared with the proxy, empty when none is configured. Used even if forwarding itself is off. */
    private fun forwardingSecret(): ByteArray =
        GlobalConfiguration.get().proxies.velocity.secret.orEmpty().toByteArray()

    /** Reports a refused message, but only the first one, since clients can send any number of them. */
    private fun warnRejected(player: Player) {
        if (warnedRejected) return
        warnedRejected = true
        module!!.log.warning(
            "[multiplex] Refused a message without a valid signature, received via ${player.name}. It was either " +
                    "forged by a client, or vane-velocity is outdated, or proxies.velocity.secret in " +
                    "paper-global.yml does not match the forwarding secret of Velocity. Further ones are not logged."
        )
    }

    /** Receives multiplex registration payloads from proxy and updates mappings. */
    @Synchronized
    override fun onPluginMessageReceived(channel: String, player: Player, bytes: ByteArray) {
        if (channel != CHANNEL_AUTH_MULTIPLEX) return

        // Players can send messages on any channel, so only trust what the proxy signed.
        val payload = AuthMultiplexSignature.open(bytes, forwardingSecret())
        if (payload == null) {
            warnRejected(player)
            return
        }

        try {
            DataInputStream(ByteArrayInputStream(payload)).use { input ->
                val multiplexerId = input.readInt()
                val oldUuid = UUID.fromString(input.readUTF())
                val oldName = input.readUTF()
                val newUuid = UUID.fromString(input.readUTF())
                val newName = input.readUTF()

                // The proxy repeats this on every connect. If nothing changed, joining already applied it.
                val previousName = authMultiplexPlayerName(newUuid)
                originalNames[oldUuid] = oldName
                if (storageAuthMultiplex[newUuid] == oldUuid && storageAuthMultiplexerId[newUuid] == multiplexerId &&
                    authMultiplexPlayerName(newUuid) == previousName
                ) {
                    return
                }

                module!!.log.info(
                    "[multiplex] Registered auth multiplexed player {$newUuid, $newName} " +
                            "from player {$oldUuid, $oldName} multiplexerId $multiplexerId"
                )
                storageAuthMultiplex[newUuid] = oldUuid
                storageAuthMultiplexerId[newUuid] = multiplexerId
                markPersistentStorageDirty()

                (val isOnline, val multiplexedPlayer = player) = module!!.server.getOfflinePlayer(newUuid)
                if (isOnline) {
                    tryInitMultiplexedPlayerName(multiplexedPlayer!!)
                }
            }
        } catch (e: IOException) {
            module!!.log.log(Level.SEVERE, "Failed to process auth multiplex message", e)
        }
    }

    /** Channel constants for auth multiplex messaging. */
    companion object {
        /** Plugin message channel used by vane proxy auth multiplexing. */
        // Must match VaneProxyPlugin.CHANNEL_AUTH_MULTIPLEX; Paper requires channel names to be lowercase
        const val CHANNEL_AUTH_MULTIPLEX: String = "vane_proxy:auth_multiplex"
    }
}
