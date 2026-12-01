package com.createdraft.mod.loader

import com.createdraft.mod.cruise.DraftCruise
import com.createdraft.mod.harness.DraftHarness
import com.createdraft.mod.harness.HarnessHold
import com.createdraft.mod.harness.FenceFollow
import com.createdraft.mod.harness.KnotCleanup
import com.createdraft.mod.shaft.ShaftHitchEntity
import com.createdraft.mod.shaft.ShaftLeash
import com.createdraft.mod.shaft.ShaftOrbit
import com.createdraft.mod.shaft.ShaftTargets
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
import net.minecraft.world.level.Level
import net.neoforged.bus.api.EventPriority
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent
import net.neoforged.neoforge.event.level.BlockEvent
import net.neoforged.neoforge.event.tick.EntityTickEvent
import net.neoforged.neoforge.event.tick.ServerTickEvent

object DraftEvents {
    private var flushArmed = false

    fun register() {
        val bus = NeoForge.EVENT_BUS
        bus.addListener(::onServerTickPre)
        bus.addListener(::onPhysicsPre)
        bus.addListener(::onEntityTickPre)
        bus.addListener(::onEntityTick)
        bus.addListener(::onJoin)
        bus.addListener(::onSneak)
        bus.addListener(EventPriority.HIGH, ::onShaft)
        bus.addListener(::onWrench)
        bus.addListener(EventPriority.HIGH, ::onBreak)
    }

    private fun onServerTickPre(event: ServerTickEvent.Pre) {
        flushArmed = true
    }

    private fun onPhysicsPre(event: ForgeSablePrePhysicsTickEvent) {
        if (!flushArmed || !event.timeStep.isFinite()) return
        flushArmed = false
        DraftHarness.flush()
    }

    private fun onEntityTickPre(event: EntityTickEvent.Pre) {
        val knot = event.entity as? LeashFenceKnotEntity ?: return
        FenceFollow.adopt(knot)
    }

    private fun onEntityTick(event: EntityTickEvent.Post) {
        val entity = event.entity
        DraftHarness.onEntityTick(entity)
        val mount = entity as? PathfinderMob
        if (mount != null) {
            DraftCruise.ensureGoal(mount)
            DraftCruise.trackRider(mount)
        }
        val living = entity as? LivingEntity
        if (living != null) KnotCleanup.watch(living)
    }

    private fun onJoin(event: EntityJoinLevelEvent) {
        val mob = event.entity as? Mob ?: return
        ShaftOrbit.ensureGoal(mob)
        val mount = mob as? PathfinderMob ?: return
        DraftCruise.ensureGoal(mount)
        HarnessHold.ensureGoal(mount)
    }

    private fun onShaft(event: PlayerInteractEvent.RightClickBlock) {
        ShaftLeash.onBlockClick(event)
        ShaftLeash.onFenceClick(event)
    }

    private fun onSneak(event: PlayerInteractEvent.EntityInteract) {
        if (event.hand != InteractionHand.MAIN_HAND) return
        if (!DraftCruise.stopFromSneak(event.entity, event.target)) return
        event.isCanceled = true
        event.cancellationResult = InteractionResult.SUCCESS
    }

    private fun onWrench(event: PlayerInteractEvent.EntityInteract) {
        if (event.hand != InteractionHand.MAIN_HAND) return
        if (!ShaftOrbit.reverse(event.entity, event.target)) return
        event.isCanceled = true
        event.cancellationResult = InteractionResult.SUCCESS
    }

    private fun onBreak(event: BlockEvent.BreakEvent) {
        val level = event.level as? Level ?: return
        if (level.isClientSide) return
        val key = BuiltInRegistries.BLOCK.getKey(event.state.block)
        if (!ShaftTargets.isDriveBlock(key.namespace, key.path)) return
        val driven = ShaftTargets.rpm(level.dimension().location(), event.pos) != null
        val hitch = ShaftHitchEntity.find(level, event.pos)
        if (hitch == null && !driven) return
        hitch?.removeFromWorld(touchKinetics = false)
        ShaftTargets.clear(level, event.pos)
    }
}
