package org.oddlama.vane.regions.event

import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Directional
import org.bukkit.block.data.type.Crafter
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.block.BlockDispenseEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.CrafterCraftEvent
import org.bukkit.event.entity.LingeringPotionSplashEvent
import org.bukkit.event.entity.PotionSplashEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.inventory.InventoryMoveItemEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.projectiles.BlockProjectileSource
import org.oddlama.vane.core.Listener
import org.oddlama.vane.core.module.Context
import org.oddlama.vane.regions.Regions
import org.oddlama.vane.regions.region.Region

/**
 * Stops mechanisms outside a region from changing what is inside it.
 *
 * These events have no player whose role could be checked, so what counts is where the mechanism
 * stands: it may affect unclaimed land and regions of the same owner, but no one else's region.
 */
class RegionBorderEnforcer(context: Context<Regions?>) : Listener<Regions?>(
    context.group(
        "BorderProtection",
        "Prevent pistons, flowing liquids, dispensers, hoppers and crafters outside of a region from affecting it. Mechanisms in regions of the same owner are always allowed. Disable this if existing builds rely on crossing region borders."
    )
) {
    /**
     * Owning regions module instance.
     */
    private val regions: Regions
        get() = requireNotNull(module)

    /**
     * Returns whether a mechanism in region [from] must not affect region [to].
     */
    private fun isForeign(from: Region?, to: Region): Boolean = from !== to && from?.owner() != to.owner()

    /**
     * Returns whether a mechanism at [source] must not affect [target].
     */
    private fun isForeign(source: Block, target: Block): Boolean {
        // Most blocks are not in any region, so look up the target first.
        val to = regions.regionAt(target) ?: return false
        return isForeign(regions.regionAt(source), to)
    }

    /**
     * Cancels liquids flowing into a foreign region.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBlockFromTo(event: BlockFromToEvent) {
        if (isForeign(event.block, event.toBlock)) {
            event.isCancelled = true
        }
    }

    /**
     * Cancels pistons pushing blocks, or their own head, into or inside a foreign region.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBlockPistonExtend(event: BlockPistonExtendEvent) {
        val piston = event.block
        val facing = (piston.blockData as? Directional)?.facing ?: event.direction
        if (isForeign(piston, piston.getRelative(facing)) ||
            event.blocks.any { isForeign(piston, it) || isForeign(piston, it.getRelative(facing)) }
        ) {
            event.isCancelled = true
        }
    }

    /**
     * Cancels pistons pulling blocks out of, or through, a foreign region.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBlockPistonRetract(event: BlockPistonRetractEvent) {
        val piston = event.block
        // Pulled blocks move towards the piston, against its facing.
        val movement = (piston.blockData as? Directional)?.facing?.oppositeFace ?: event.direction
        if (event.blocks.any { isForeign(piston, it) || isForeign(piston, it.getRelative(movement)) }) {
            event.isCancelled = true
        }
    }

    /**
     * Cancels dispensers acting on a block in a foreign region, for example by emptying a bucket.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onBlockDispense(event: BlockDispenseEvent) {
        val dispenser = event.block
        // Droppers only ever drop items or fill containers, see onInventoryMoveItem.
        if (dispenser.type != Material.DISPENSER) {
            return
        }

        val facing = (dispenser.blockData as? Directional)?.facing ?: return
        if (isForeign(dispenser, dispenser.getRelative(facing))) {
            event.isCancelled = true
        }
    }

    /**
     * Returns the dispenser that shot [projectile], if it was one.
     */
    private fun dispenserOf(projectile: Projectile): Block? = (projectile.shooter as? BlockProjectileSource)?.block

    /**
     * Returns whether a mechanism at [source] must not affect [target].
     */
    private fun isForeign(source: Block, target: Location): Boolean {
        val to = regions.regionAt(target) ?: return false
        return isForeign(regions.regionAt(source), to)
    }

    /**
     * Removes projectiles shot by a dispenser when they hit something in a foreign region.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onProjectileHit(event: ProjectileHitEvent) {
        val dispenser = dispenserOf(event.entity) ?: return
        val foreign = event.hitBlock?.let { isForeign(dispenser, it) }
            ?: event.hitEntity?.let { isForeign(dispenser, it.location) }
            ?: false
        if (foreign) {
            event.isCancelled = true
            // It would keep flying otherwise.
            event.entity.remove()
        }
    }

    /**
     * Shields entities in a foreign region from potions that a dispenser splashed next to it.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onPotionSplash(event: PotionSplashEvent) {
        val dispenser = dispenserOf(event.entity) ?: return
        for (target in event.affectedEntities) {
            if (isForeign(dispenser, target.location)) {
                event.setIntensity(target, 0.0)
            }
        }
    }

    /**
     * Cancels clouds of lingering potions shot by a dispenser when they reach into a foreign region.
     * The cloud does not know the dispenser, so its effects cannot be cancelled individually later.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onLingeringPotionSplash(event: LingeringPotionSplashEvent) {
        val dispenser = dispenserOf(event.entity) ?: return
        val center = event.areaEffectCloud.location
        val radius = event.areaEffectCloud.radius.toDouble()
        val offsets = listOf(-radius, 0.0, radius)
        if (offsets.any { x -> offsets.any { z -> isForeign(dispenser, center.clone().add(x, 0.0, z)) } }) {
            event.isCancelled = true
        }
    }

    /**
     * Cancels hoppers, droppers and crafters moving items out of or into containers in a foreign region.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onInventoryMoveItem(event: InventoryMoveItemEvent) {
        val initiator = event.initiator
        val other = if (initiator === event.source) event.destination else event.source
        val to = regionAt(other) ?: return
        if (isForeign(regionAt(initiator), to)) {
            event.isCancelled = true
        }
    }

    /**
     * Cancels crafters filling a container in a foreign region before they use up any ingredients.
     * Cancelling only the move, see [onInventoryMoveItem], would make them drop the result instead.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onCrafterCraft(event: CrafterCraftEvent) {
        val crafter = event.block
        val orientation = (crafter.blockData as? Crafter)?.orientation ?: return
        // Orientations are named after the output side, followed by the side the top points to.
        val target = crafter.getRelative(BlockFace.valueOf(orientation.name.substringBefore('_')))
        if (isForeign(crafter, target) && target.getState(false) is InventoryHolder) {
            event.isCancelled = true
        }
    }

    /**
     * Returns the region an inventory's block or entity is in, if any.
     */
    private fun regionAt(inventory: Inventory): Region? = inventory.location?.let(regions::regionAt)
}
