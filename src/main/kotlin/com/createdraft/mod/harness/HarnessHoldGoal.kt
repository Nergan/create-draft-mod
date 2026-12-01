package com.createdraft.mod.harness

import com.createdraft.mod.attach.ModAttachments
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.phys.Vec3
import java.util.EnumSet

/**
 * A mob tied to a contraption stands still until someone rides it or cruise is on.
 * Without this, a horse keeps its "run around" goal and only strains the lead.
 */
class HarnessHoldGoal(private val mob: PathfinderMob) : Goal() {
    init {
        setFlags(EnumSet.of(Flag.MOVE))
    }

    override fun canUse(): Boolean = holding()

    override fun canContinueToUse(): Boolean = holding()

    override fun tick() {
        mob.navigation.stop()
        val motion = mob.deltaMovement
        mob.deltaMovement = Vec3(0.0, motion.y, 0.0)
    }

    private fun holding(): Boolean {
        if (mob.level().isClientSide || !mob.isAlive) return false
        if (mob.controllingPassenger != null) return false
        if (ModAttachments.peek(mob)?.cruise == true) return false
        return HarnessFinder.find(mob) != null
    }
}

object HarnessHold {
    fun ensureGoal(mob: PathfinderMob) {
        if (mob.level().isClientSide) return
        val present = mob.goalSelector.availableGoals.any { it.goal is HarnessHoldGoal }
        if (!present) mob.goalSelector.addGoal(0, HarnessHoldGoal(mob))
    }
}
