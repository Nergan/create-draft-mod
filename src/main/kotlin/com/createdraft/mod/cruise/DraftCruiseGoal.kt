package com.createdraft.mod.cruise

import com.createdraft.mod.attach.ModAttachments
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.goal.Goal
import java.util.EnumSet

/**
 * Круиз ведёт маунта по сохранённому направлению, когда седока уже нет.
 * Пока седок на месте, ход задаёт клиент, как будто зажата клавиша вперёд.
 */
class DraftCruiseGoal(private val mob: PathfinderMob) : Goal() {
    init {
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK))
    }

    override fun canUse(): Boolean = active()

    override fun canContinueToUse(): Boolean = active()

    override fun tick() {
        val state = ModAttachments.peek(mob) ?: return
        val dest = mob.position().add(state.cruiseX * 6.0, 0.0, state.cruiseZ * 6.0)
        mob.navigation.moveTo(dest.x, dest.y, dest.z, 1.0)
        mob.lookControl.setLookAt(dest.x, mob.eyeY, dest.z)
    }

    private fun active(): Boolean {
        if (mob.level().isClientSide) return false
        val state = ModAttachments.peek(mob) ?: return false
        if (!state.cruise) return false
        if (mob.controllingPassenger != null) return false
        return true
    }
}
