package org.oddlama.vane.permissions.argumentTypes

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.StringReader
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder.literal
import com.mojang.brigadier.builder.RequiredArgumentBuilder.argument
import com.mojang.brigadier.exceptions.CommandSyntaxException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PermissionGroupArgumentTypeTest {
    private val groups = mutableMapOf("default" to setOf("a"), "admin" to setOf("b"))

    @Test
    fun `accepts configured groups only`() {
        val type = PermissionGroupArgumentType.permissionGroup(groups)
        assertEquals("admin", type.parse(StringReader("admin")))
        val error = assertFailsWith<CommandSyntaxException> { type.parse(StringReader("amdin")) }
        assertEquals("Unknown permission group: amdin", error.rawMessage.string)
    }

    @Test
    fun `follows configuration changes`() {
        val type = PermissionGroupArgumentType.permissionGroup(groups)
        // The module refills the same map when its configuration is reloaded.
        groups.clear()
        groups["builder"] = setOf("c")
        assertEquals("builder", type.parse(StringReader("builder")))
        assertFailsWith<CommandSyntaxException> { type.parse(StringReader("admin")) }
    }

    @Test
    fun `accepts removed groups when unknown names are allowed`() {
        val type = PermissionGroupArgumentType.anyPermissionGroup(groups)
        assertEquals("retired", type.parse(StringReader("retired")))
    }

    /** `/permission list permissions` takes a group or a player, and tries the group first. */
    @Test
    fun `player names fall through to the player argument`() {
        var matched = ""
        val dispatcher = CommandDispatcher<Any>()
        dispatcher.register(
            literal<Any>("permissions")
                .then(
                    argument<Any, String>("permissionGroup", PermissionGroupArgumentType.permissionGroup(groups))
                        .executes { matched = "group"; 1 }
                )
                .then(
                    argument<Any, String>("offlinePlayer", StringArgumentType.word())
                        .executes { matched = "player"; 1 }
                )
        )

        dispatcher.execute("permissions 0xDeleted", Any())
        assertEquals("player", matched)
        dispatcher.execute("permissions admin", Any())
        assertEquals("group", matched)
    }
}
