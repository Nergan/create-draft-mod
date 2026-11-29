package com.createdraft.mod.shaft

import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent

object ShaftLeash {
    fun onBlockClick(event: PlayerInteractEvent.RightClickBlock) {
        if (event.level.isClientSide || !CreateKinetics.loaded()) return
        val state = event.level.getBlockState(event.pos)
        val key = BuiltInRegistries.BLOCK.getKey(state.block)
        if (!ShaftTargets.isDriveBlock(key.namespace, key.path)) return
        val player = event.entity
        val mobs = event.level.getEntitiesOfClass(LivingEntity::class.java, player.boundingBox.inflate(10.0)) {
            it is Leashable && it.leashHolder == player
        }
        if (mobs.isEmpty()) return
        event.isCanceled = true
        event.cancellationResult = InteractionResult.SUCCESS
        val hitch = ShaftHitchEntity.place(event.level, Vec3.atCenterOf(event.pos))
        for (mob in mobs) {
            (mob as Leashable).setLeashedTo(hitch, true)
        }
    }
}
