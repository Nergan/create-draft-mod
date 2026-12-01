package com.createdraft.mod.harness

import com.createdraft.mod.shaft.ShaftHitchEntity
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer
import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.BlockTags
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.hypot

/**
 * Ванильный узел поводка привязан к блоку забора и не является висящей сущностью.
 * Сборка Sable уносит забор и не трогает узел, узел видит пустое место и роняет поводок.
 * Свой узел помнит блок и каждый тик встаёт в его мировую точку, в том числе на корабле.
 */
object FenceFollow {
    private val live = Collections.newSetFromMap(WeakHashMap<ShaftHitchEntity, Boolean>())
    private val moving = ArrayList<Pair<ShaftHitchEntity, BlockPos>>()

    fun track(hitch: ShaftHitchEntity) {
        if (hitch.fenceAnchor != null) live.add(hitch)
    }

    fun find(level: Level, pos: BlockPos): ShaftHitchEntity? {
        return live.firstOrNull { !it.isRemoved && it.level() == level && it.fenceAnchor == pos }
    }

    /** Забирает поводок у ванильного узла, пока тот ещё жив. */
    fun adopt(knot: LeashFenceKnotEntity) {
        val level = knot.level() as? ServerLevel ?: return
        if (knot.isRemoved) return
        val box = AABB(knot.blockPosition()).inflate(16.0)
        val mobs = level.getEntitiesOfClass(LivingEntity::class.java, box) {
            it is Leashable && it.leashHolder == knot
        }
        if (mobs.isEmpty()) return
        val hitch = ShaftHitchEntity.placeFence(level, knot.blockPosition())
        for (mob in mobs) {
            (mob as Leashable).setLeashedTo(hitch, true)
        }
        knot.discard()
    }

    fun remember(level: ServerLevel, blocks: Iterable<BlockPos>) {
        moving.clear()
        val moved = HashSet<BlockPos>()
        for (block in blocks) moved.add(block)
        if (moved.isEmpty()) return
        val snapshot = live.toList()
        for (hitch in snapshot) {
            if (hitch.isRemoved || hitch.level() != level) continue
            val anchor = hitch.fenceAnchor ?: continue
            if (anchor in moved) moving.add(hitch to anchor)
        }
    }

    fun retarget(transform: SubLevelAssemblyHelper.AssemblyTransform) {
        for ((hitch, old) in moving) {
            if (hitch.isRemoved) continue
            hitch.fenceAnchor = transform.apply(old)
            hitch.snapToAnchor()
        }
        moving.clear()
    }

    /**
     * Забор на миг пропадает, когда Sable переносит его на корабль или обратно.
     * Пока блок ещё есть в мире, якорь не меняется. Иначе ищем тот же забор
     * на корабле в этой точке или обратно в мире.
     */
    fun rebind(level: ServerLevel, anchor: BlockPos): BlockPos? {
        if (isFence(level, anchor)) return anchor
        val onShip = fenceOnShip(level, anchor)
        if (onShip != null) return onShip
        return fenceBackInWorld(level, anchor)
    }

    private fun isFence(level: Level, pos: BlockPos): Boolean {
        return level.getBlockState(pos).`is`(BlockTags.FENCES)
    }

    private fun nearbyFence(level: Level, around: BlockPos): BlockPos? {
        if (isFence(level, around)) return around
        var found: BlockPos? = null
        var best = 3.0
        for (dx in -1..1) {
            for (dy in -1..1) {
                for (dz in -1..1) {
                    if (dx == 0 && dy == 0 && dz == 0) continue
                    val pos = around.offset(dx, dy, dz)
                    if (!isFence(level, pos)) continue
                    val dist = hypot(dx.toDouble(), hypot(dy.toDouble(), dz.toDouble()))
                    if (dist < best) {
                        best = dist
                        found = pos
                    }
                }
            }
        }
        return found
    }

    private fun fenceOnShip(level: ServerLevel, worldPos: BlockPos): BlockPos? {
        val sub = SableImpulse.contraptionAt(level, worldPos) ?: return null
        val plot = try {
            sub.logicalPose().transformPositionInverse(Vec3.atCenterOf(worldPos))
        } catch (_: Throwable) {
            return null
        }
        return nearbyFence(level, BlockPos.containing(plot))
    }

    private fun fenceBackInWorld(level: ServerLevel, plotPos: BlockPos): BlockPos? {
        val container = try {
            ServerSubLevelContainer.getContainer(level)
        } catch (_: Throwable) {
            null
        } ?: return null
        if (!container.inBounds(plotPos)) return null
        val sub = container.getPlot(ChunkPos(plotPos))?.subLevel as? ServerSubLevel ?: return null
        if (sub.isRemoved) return null
        val world = try {
            sub.logicalPose().transformPosition(Vec3.atCenterOf(plotPos))
        } catch (_: Throwable) {
            return null
        }
        return nearbyFence(level, BlockPos.containing(world))
    }

    /**
     * Мировая точка центра блока. На плоте блок лежит в координатах плота,
     * а поводок должен мерить расстояние в мире, иначе он длиннее десяти блоков.
     */
    fun worldCenter(level: ServerLevel, anchor: BlockPos): Vec3? {
        val fence = level.getBlockState(anchor).`is`(BlockTags.FENCES)
        if (!fence) return null
        val container = try {
            ServerSubLevelContainer.getContainer(level)
        } catch (_: Throwable) {
            null
        }
        if (container == null || !container.inBounds(anchor)) return Vec3.atCenterOf(anchor)
        val sub = container.getPlot(ChunkPos(anchor))?.subLevel as? ServerSubLevel ?: return null
        if (sub.isRemoved) return null
        return sub.logicalPose().transformPosition(Vec3.atCenterOf(anchor))
    }
}
