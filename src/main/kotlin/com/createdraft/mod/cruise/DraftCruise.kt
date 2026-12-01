package com.createdraft.mod.cruise

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.logic.DraftForce
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.player.Player

object DraftCruise {
    fun ensureGoal(mob: PathfinderMob) {
        if (mob.level().isClientSide || !VanillaMounts.isVanillaMount(mob)) return
        val present = mob.goalSelector.availableGoals.any { it.goal is DraftCruiseGoal }
        if (!present) {
            mob.goalSelector.addGoal(0, DraftCruiseGoal(mob))
        }
    }

    /** While the rider is steering, keep the saved heading current for the moment they get off. */
    fun trackRider(mount: PathfinderMob) {
        if (mount.level().isClientSide || !VanillaMounts.isVanillaMount(mount)) return
        val state = ModAttachments.peek(mount) ?: return
        if (!state.cruise) return
        val rider = mount.controllingPassenger as? Player ?: return
        val look = rider.lookAngle
        val (x, z) = DraftForce.cruiseDirection(0.0, 0.0, look.x, look.z)
        state.cruiseX = x
        state.cruiseZ = z
    }

    /** Крадёжный клик снимает круиз. Поводок при этом не рвётся. */
    fun stopFromSneak(player: Player, target: net.minecraft.world.entity.Entity): Boolean {
        if (player.level().isClientSide || !player.isShiftKeyDown) return false
        val state = ModAttachments.peek(target) ?: return false
        if (!state.cruise) return false
        state.cruise = false
        return true
    }
}
