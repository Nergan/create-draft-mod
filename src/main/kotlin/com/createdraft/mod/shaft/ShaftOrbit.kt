package com.createdraft.mod.shaft

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.player.Player
import java.util.EnumSet

/**
 * A leashed mob that can walk circles the shaft. The goal only aims;
 * the hitch turns that motion into RPM.
 */
class ShaftOrbitGoal(private val mob: Mob) : Goal() {
    init {
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK))
    }

    override fun canUse(): Boolean = hitch() != null && mob.controllingPassenger == null

    override fun canContinueToUse(): Boolean = canUse()

    override fun tick() {
        val hitch = hitch() ?: return
        val state = ModAttachments.getOrCreate(mob)
        val offset = mob.position().subtract(hitch.position())
        val (x, z) = ShaftDrive.orbitStep(offset.x, offset.z, state.orbitSign)
        val destX = hitch.x + x
        val destZ = hitch.z + z
        val yaw = ShaftDrive.facingYaw(offset.x, offset.z, state.orbitSign).toFloat()
        mob.yRot = yaw
        mob.yBodyRot = yaw
        mob.yHeadRot = yaw
        mob.navigation.stop()
        mob.moveControl.setWantedPosition(destX, mob.y, destZ, 1.0)
        mob.lookControl.setLookAt(mob.x + (x - offset.x), mob.eyeY, mob.z + (z - offset.z))
    }

    private fun hitch(): ShaftHitchEntity? {
        if (mob.level().isClientSide || !mob.isAlive) return null
        val holder = (mob as? Leashable)?.leashHolder ?: return null
        val hitch = holder as? ShaftHitchEntity ?: return null
        if (hitch.fenceAnchor != null) return null
        return hitch
    }
}

object ShaftOrbit {
    fun ensureGoal(mob: Mob) {
        if (mob.level().isClientSide) return
        val present = mob.goalSelector.availableGoals.any { it.goal is ShaftOrbitGoal }
        if (!present) mob.goalSelector.addGoal(0, ShaftOrbitGoal(mob))
    }

    fun holdingWrench(player: Player): Boolean {
        val key = BuiltInRegistries.ITEM.getKey(player.mainHandItem.item)
        return key.namespace == "create" && key.path == "wrench"
    }

    /** Reverse the circle. Returns false when this click is not ours. */
    fun reverse(player: Player, target: net.minecraft.world.entity.Entity): Boolean {
        if (player.level().isClientSide || !holdingWrench(player)) return false
        val mob = target as? Mob ?: return false
        val hitch = (mob as? Leashable)?.leashHolder as? ShaftHitchEntity ?: return false
        if (hitch.fenceAnchor != null) return false
        val state = ModAttachments.getOrCreate(mob)
        state.orbitSign = if (state.orbitSign < 0) 1 else -1
        return true
    }
}
