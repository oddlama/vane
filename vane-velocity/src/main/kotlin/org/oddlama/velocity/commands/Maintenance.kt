package org.oddlama.velocity.commands

import com.velocitypowered.api.command.SimpleCommand
import com.velocitypowered.api.proxy.Player
import org.oddlama.vane.proxycore.commands.ProxyMaintenanceCommand
import org.oddlama.velocity.Velocity
import org.oddlama.velocity.compat.VelocityCompatProxyCommandSender
import org.oddlama.velocity.compat.VelocityCompatProxyPlayer

/**
 * Velocity command adapter for maintenance mode management.
 *
 * @param plugin active Velocity plugin instance.
 */
class Maintenance(plugin: Velocity) : SimpleCommand {
    /**
     * Backing proxy-core command implementation.
     */
    private val cmd = ProxyMaintenanceCommand("vane_proxy.commands.maintenance", plugin)

    /**
     * Executes the maintenance command for a player or the console.
     *
     * Players must be passed as [VelocityCompatProxyPlayer]: the command only checks permissions
     * of senders that have a player identity.
     *
     * @param invocation Velocity command invocation context.
     */
    override fun execute(invocation: SimpleCommand.Invocation) {
        val source = invocation.source()
        val sender = if (source is Player) {
            VelocityCompatProxyPlayer(source)
        } else {
            VelocityCompatProxyCommandSender(source)
        }
        cmd.execute(sender, invocation.arguments())
    }
}
