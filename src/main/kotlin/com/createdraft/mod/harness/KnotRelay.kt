package com.createdraft.mod.harness

import dev.ryanhcode.sable.api.SubLevelHelper
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer
import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.BlockTags
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
import net.minecraft.world.level.ChunkPos

/**
 * Сборка уносит забор в плот, а узел поводка остаётся в мире и через сотню
 * тиков видит, что забора нет. Узел переезжает на забор плота и возвращается
 * на забор мира, когда конструкцию разбирают.
 */
object KnotRelay {
    fun relay(knot: LeashFenceKnotEntity) {
        val level = knot.level() as? ServerLevel ?: return
        if (knot.isRemoved) return
        val container = try {
            ServerSubLevelContainer.getContainer(level)
        } catch (_: Throwable) {
            return
        } ?: return
        val here = knot.blockPosition()
        val hereIsFence = level.getBlockState(here).`is`(BlockTags.FENCES)
        if (container.inBounds(here)) {
            if (hereIsFence) return
            val sub = container.getPlot(ChunkPos(here))?.subLevel as? ServerSubLevel ?: return
            if (sub.isRemoved) return
            val world = sub.logicalPose().transformPosition(knot.position())
            if (!level.getBlockState(BlockPos.containing(world)).`is`(BlockTags.FENCES)) return
            SubLevelHelper.popEntityLocal(sub, knot)
            knot.setPos(knot.x, knot.y, knot.z)
            return
        }
        if (hereIsFence) return
        val sub = SableImpulse.contraptionAt(level, here) ?: return
        val plot = sub.logicalPose().transformPositionInverse(knot.position())
        val plotPos = BlockPos.containing(plot)
        if (!container.inBounds(plotPos)) return
        if (!level.getBlockState(plotPos).`is`(BlockTags.FENCES)) return
        SubLevelHelper.pushEntityLocal(sub, knot)
        knot.setPos(knot.x, knot.y, knot.z)
    }
}
