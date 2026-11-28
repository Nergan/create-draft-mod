package com.createdraft.mod.harness

import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.tags.BlockTags
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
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
        val level = holder.level()
        if (level.isClientSide) return null
        val pos = holder.blockPosition()
        val onFence = holder is LeashFenceKnotEntity || level.getBlockState(pos).`is`(BlockTags.FENCES)
        if (!onFence) return null
        val subLevel = SableImpulse.contraptionAt(level, pos) ?: return null
        return HarnessLink(subLevel, holder.position())
    }
}
