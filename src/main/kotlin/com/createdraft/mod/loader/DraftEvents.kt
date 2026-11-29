package com.createdraft.mod.loader

import com.createdraft.mod.cruise.DraftCruise
import com.createdraft.mod.harness.DraftHarness
import com.createdraft.mod.shaft.ShaftLeash
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.player.Player
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent
import net.neoforged.neoforge.event.entity.EntityMountEvent
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent
import net.neoforged.neoforge.event.tick.EntityTickEvent
import net.neoforged.neoforge.event.tick.ServerTickEvent

object DraftEvents {
    private var flushArmed = false

    fun register() {
        val bus = NeoForge.EVENT_BUS
        bus.addListener(::onServerTickPre)
        bus.addListener(::onPhysicsPre)
        bus.addListener(::onEntityTick)
        bus.addListener(::onJoin)
        bus.addListener(::onMount)
        bus.addListener(::onSneak)
        bus.addListener(::onShaft)
    }

    private fun onServerTickPre(event: ServerTickEvent.Pre) {
        flushArmed = true
    }

    private fun onPhysicsPre(event: ForgeSablePrePhysicsTickEvent) {
        if (!flushArmed || !event.timeStep.isFinite()) return
        flushArmed = false
        DraftHarness.flush()
    }

    private fun onEntityTick(event: EntityTickEvent.Post) {
        DraftHarness.onEntityTick(event.entity)
    }

    private fun onJoin(event: EntityJoinLevelEvent) {
        val mob = event.entity as? PathfinderMob ?: return
        DraftCruise.ensureGoal(mob)
    }

    private fun onMount(event: EntityMountEvent) {
        val mount = event.entityBeingMounted as? PathfinderMob ?: return
        val rider = event.entityMounting as? Player ?: return
        DraftCruise.onMountChange(mount, rider, event.isMounting)
    }

    private fun onShaft(event: PlayerInteractEvent.RightClickBlock) {
        ShaftLeash.onBlockClick(event)
    }

    private fun onSneak(event: PlayerInteractEvent.EntityInteract) {
        if (!DraftCruise.stopFromSneak(event.entity, event.target)) return
        event.isCanceled = true
        event.cancellationResult = InteractionResult.SUCCESS
    }
}
