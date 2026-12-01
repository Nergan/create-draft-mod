package com.createdraft.mod.shaft

import com.createdraft.mod.CreateDraftMod
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.AABB

/**
 * Достижение за первое вращение, которое поводок отдал в сеть Create.
 * Критерий ванильный `minecraft:impossible`: его выдаёт только этот вызов.
 */
object DraftAdvancements {
    private val NOT_BLACK = ResourceLocation.fromNamespaceAndPath(CreateDraftMod.MOD_ID, "not_black")

    fun grant(level: ServerLevel, pos: BlockPos, mobs: List<LivingEntity>) {
        val riders = mobs.mapNotNull { it.controllingPassenger as? ServerPlayer }
        val players = if (riders.isNotEmpty()) {
            riders
        } else {
            level.getEntitiesOfClass(ServerPlayer::class.java, AABB(pos).inflate(12.0))
        }
        if (players.isEmpty()) return
        val holder = try {
            level.server.advancements.get(NOT_BLACK)
        } catch (error: Throwable) {
            CreateDraftMod.LOGGER.debug("Advancement lookup skipped: {}", error.toString())
            null
        } ?: return
        for (player in players) {
            try {
                player.advancements.award(holder, "generated")
            } catch (error: Throwable) {
                CreateDraftMod.LOGGER.debug("Advancement grant skipped: {}", error.toString())
            }
        }
    }
}
