package com.createdraft.mod.cruise

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.harness.HarnessFinder
import com.createdraft.mod.logic.DraftForce
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.player.Player

object DraftCruise {
    fun ensureGoal(mob: PathfinderMob) {
        if (mob.level().isClientSide || !VanillaMounts.canSteer(mob)) return
        val present = mob.goalSelector.availableGoals.any { it.goal is DraftCruiseGoal }
        if (!present) {
            mob.goalSelector.addGoal(0, DraftCruiseGoal(mob))
        }
    }

    /**
     * Пока седок на месте, курс — его взгляд. После спешивания круиз остаётся
     * только у моба, запряжённого в конструкцию. На свободном мобе он гаснет.
     */
    fun trackRider(mount: PathfinderMob) {
        if (mount.level().isClientSide || !VanillaMounts.isVanillaMount(mount)) return
        val state = ModAttachments.peek(mount) ?: return
        if (!VanillaMounts.canSteer(mount)) {
            state.cruise = false
            return
        }
        val rider = mount.controllingPassenger as? Player
        if (rider != null) {
            if (!state.cruise) return
            val look = rider.lookAngle
            val (x, z) = DraftForce.cruiseDirection(0.0, 0.0, look.x, look.z)
            state.cruiseX = x
            state.cruiseZ = z
            return
        }
        if (state.cruise && HarnessFinder.find(mount) == null) state.cruise = false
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
