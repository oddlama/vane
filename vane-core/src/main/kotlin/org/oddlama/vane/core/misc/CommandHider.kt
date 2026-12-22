package org.oddlama.vane.core.misc

import com.mojang.brigadier.exceptions.CommandSyntaxException
import io.papermc.paper.command.brigadier.MessageComponentSerializer
import io.papermc.paper.configuration.GlobalConfiguration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.minecraft.util.StringUtil
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.command.UnknownCommandEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.oddlama.vane.core.Core
import org.oddlama.vane.core.Listener
import org.oddlama.vane.core.module.Context
import org.oddlama.vane.util.Nms

/**
 * Replaces permission-denied command feedback with the server's unknown-command output.
 *
 * @param context listener context.
 */
class CommandHider(context: Context<Core?>) : Listener<Core?>(
    context.group(
        "HideCommands",
        "Hide error messages for all commands for which a player has no permission, by displaying the default unknown command message instead."
    )
) {
    /** Returns whether a command preprocess event should be allowed to continue. */
    private fun allowCommandEvent(message: String, player: Player): Boolean {
        val trimmed = message.trim()
        if (!trimmed.startsWith("/")) return false

        val raw = trimmed.substring(1)
        val id = raw.substringBefore(' ')

        val command = module!!.server.commandMap.knownCommands[id] ?: return true
        return command.testPermissionSilent(player)
    }

    /** Handles command preprocessing and hides permission-denied command hints. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onPlayerCommandPreprocess(event: PlayerCommandPreprocessEvent) {
        if (!allowCommandEvent(event.message, event.player)) {
            event.isCancelled = true
            sendUnknownCommand(event.player, event.message.removePrefix("/"))
        }
    }

    /**
     * Reports [commandLine] as unknown the way the server does, including its config option and event, so
     * that the output cannot be told apart from that of a command which really does not exist.
     */
    private fun sendUnknownCommand(player: Player, commandLine: String) {
        val message = unknownCommandMessage(commandLine)
            .takeIf { GlobalConfiguration.get().messages.sendCommandParseFailureMessage }
        val event = UnknownCommandEvent(Nms.getPlayer(player).createCommandSourceStack(), commandLine, message)
        event.callEvent()
        event.message()?.let(player::sendMessage)
    }

    /** Builds the message for unknown commands. */
    companion object {
        /** Mirrors the message built by `Commands.finishParsing` for an unknown [commandLine] (without slash). */
        @JvmStatic
        fun unknownCommandMessage(commandLine: String): Component {
            val error = CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create()
            val context = Component.text()
                .color(NamedTextColor.GRAY)
                .clickEvent(ClickEvent.suggestCommand("/" + StringUtil.filterText(commandLine)))
                .append(Component.text(""))
                .append(Component.text(commandLine, NamedTextColor.RED, TextDecoration.UNDERLINED))
                .append(Component.translatable("command.context.here", NamedTextColor.RED, TextDecoration.ITALIC))
            return Component.text()
                .color(NamedTextColor.RED)
                .append(MessageComponentSerializer.message().deserialize(error.rawMessage))
                .append(Component.newline())
                .append(context)
                .build()
        }
    }
}
