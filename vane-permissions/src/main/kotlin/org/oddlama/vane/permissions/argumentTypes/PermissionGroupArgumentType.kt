package org.oddlama.vane.permissions.argumentTypes

import com.mojang.brigadier.LiteralMessage
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.suggestion.SuggestionsBuilder
import io.papermc.paper.command.brigadier.argument.CustomArgumentType
import java.util.concurrent.CompletableFuture

/**
 * Brigadier argument type that validates and suggests configured permission group names.
 *
 * @property permissionGroups the configured groups.
 * @property allowUnknown whether names of groups that are not configured are accepted, too.
 */
class PermissionGroupArgumentType private constructor(
    private val permissionGroups: Map<String, Set<String>>,
    private val allowUnknown: Boolean
) : CustomArgumentType.Converted<String, String> {
    /**
     * Returns the group name unchanged. Unknown names are rejected unless [allowUnknown] is set, which
     * also lets the command fall through to a sibling argument, such as a player name.
     */
    @Throws(CommandSyntaxException::class)
    override fun convert(nativeType: String): String {
        if (!allowUnknown && nativeType !in permissionGroups) throw UNKNOWN_GROUP.create(nativeType)
        return nativeType
    }

    /** Uses Brigadier string parsing for the underlying native type. */
    override fun getNativeType(): ArgumentType<String> = StringArgumentType.string()

    /** Suggests known group names that contain the currently typed input. */
    override fun <S : Any> listSuggestions(
        context: CommandContext<S>,
        builder: SuggestionsBuilder
    ): CompletableFuture<Suggestions> {
        val remaining = builder.remaining
        permissionGroups.keys
            .asSequence()
            .filter { remaining.isBlank() || it.contains(remaining) }
            .forEach(builder::suggest)
        return builder.buildFuture()
    }

    /** Static factories for permission group argument creation. */
    companion object {
        private val UNKNOWN_GROUP = DynamicCommandExceptionType { LiteralMessage("Unknown permission group: $it") }

        /** Creates an argument that only accepts groups in [permissionGroups]. */
        fun permissionGroup(permissionGroups: Map<String, Set<String>>): PermissionGroupArgumentType =
            PermissionGroupArgumentType(permissionGroups, allowUnknown = false)

        /**
         * Creates an argument that suggests [permissionGroups] but accepts any name, so that players can
         * still be removed from groups that are no longer configured.
         */
        fun anyPermissionGroup(permissionGroups: Map<String, Set<String>>): PermissionGroupArgumentType =
            PermissionGroupArgumentType(permissionGroups, allowUnknown = true)
    }
}
