package com.createdraft.mod.harness

import com.createdraft.mod.shaft.ShaftHitchEntity
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer
import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.BlockTags
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.phys.Vec3

data class HarnessLink(val subLevel: ServerSubLevel, val anchor: Vec3)

/**
 * Ванильный поводок 1.21.1 вяжется к блоку из `#minecraft:fences`.
 * Узел — [LeashFenceKnotEntity], и Sable оставляет его внутри конструкции.
 * Поводок к игроку или другому мобу конструкцию не тянет.
 */
object HarnessFinder {
    fun find(mob: LivingEntity): HarnessLink? {
        if (mob.level().isClientSide) return null
        if (mob !is Leashable) return null
        val holder = mob.leashHolder ?: return null
        if (!holder.isAlive || holder is LivingEntity) return null
        if (holder is ShaftHitchEntity) {
            holder.snapToAnchor()
            val subLevel = holder.ship() ?: return null
            return HarnessLink(subLevel, holder.position())
        }
        val level = holder.level()
        if (level.isClientSide) return null
        val onFence = holder is LeashFenceKnotEntity || level.getBlockState(holder.blockPosition()).`is`(BlockTags.FENCES)
        if (!onFence) return null
        val subLevel = shipOf(holder) ?: return null
        return HarnessLink(subLevel, SableImpulse.worldPoint(level, holder.position()))
    }

    private fun shipOf(holder: Entity): ServerSubLevel? {
        val level = holder.level() as? ServerLevel ?: return null
        try {
            val container = ServerSubLevelContainer.getContainer(level) ?: return SableImpulse.contraptionAt(level, holder.blockPosition())
            val pos = holder.blockPosition()
            if (container.inBounds(pos)) {
                val sub = container.getPlot(ChunkPos(pos))?.subLevel as? ServerSubLevel
                if (sub != null && !sub.isRemoved) return sub
            }
        } catch (_: Throwable) {
        }
        return SableImpulse.contraptionAt(level, holder.blockPosition())
    }
}
