package com.createdraft.mod.cruise

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.config.DraftServerConfig
import com.createdraft.mod.harness.HarnessFinder
import com.createdraft.mod.harness.SableImpulse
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

    fun onMountChange(mount: PathfinderMob, rider: Player, mounting: Boolean) {
        if (mount.level().isClientSide || !VanillaMounts.isVanillaMount(mount)) return
        if (mounting) {
            ModAttachments.peek(mount)?.cruise = false
            return
        }
        if (!DraftServerConfig.snapshot().enabled) return
        if (HarnessFinder.find(mount) == null) return
        val motion = SableImpulse.worldDisplacement(mount)
        val look = mount.lookAngle
        val (x, z) = DraftForce.cruiseDirection(motion.x, motion.z, look.x, look.z)
        val state = ModAttachments.getOrCreate(mount)
        state.cruise = true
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
