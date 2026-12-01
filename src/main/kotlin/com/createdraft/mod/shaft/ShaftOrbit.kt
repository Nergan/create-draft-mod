package com.createdraft.mod.shaft

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.player.Player
import kotlin.math.hypot
import java.util.EnumSet

/**
 * A leashed mob that can walk circles the shaft. Movement looks along the
 * tangent. The hitch turns the actual steps into RPM.
 */
class ShaftOrbitGoal(private val mob: Mob) : Goal() {
    init {
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK))
    }

    override fun canUse(): Boolean = kineticHitch(mob) != null && mob.controllingPassenger == null

    override fun canContinueToUse(): Boolean = canUse()

    override fun stop() {
        mob.navigation.stop()
    }

    override fun tick() {
        val hitch = kineticHitch(mob) ?: return
        val offsetX = mob.x - hitch.x
        val offsetZ = mob.z - hitch.z
        val radius = hypot(offsetX, offsetZ)
        val sign = ModAttachments.getOrCreate(mob).orbitSign
        val (aimX, aimZ) = ShaftDrive.orbitAim(offsetX, offsetZ, sign)
        val tx = if (radius < 0.2) 0.0 else -offsetZ / radius * (if (sign < 0) -1.0 else 1.0)
        val tz = if (radius < 0.2) 0.0 else offsetX / radius * (if (sign < 0) -1.0 else 1.0)
        val pace = if (radius >= 0.2 && crowded(hitch, tx, tz)) 0.62 else 1.0
        val yaw = ShaftDrive.facingYaw(if (radius < 0.2) aimX else offsetX, if (radius < 0.2) aimZ else offsetZ, sign).toFloat()
        val destX = hitch.x + aimX
        val destZ = hitch.z + aimZ
        mob.yRot = yaw
        mob.yBodyRot = yaw
        mob.yHeadRot = yaw
        mob.navigation.stop()
        mob.moveControl.setWantedPosition(destX, mob.y, destZ, pace)
        mob.lookControl.setLookAt(destX, mob.eyeY, destZ)
    }

    /** The mob behind a neighbour slows a little, so they spread instead of shoving. */
    private fun crowded(hitch: ShaftHitchEntity, tx: Double, tz: Double): Boolean {
        val box = mob.boundingBox.inflate(1.15)
        val others = mob.level().getEntitiesOfClass(Mob::class.java, box) { other ->
            other !== mob && other is Leashable && other.leashHolder == hitch
        }
        return others.any { other ->
            val dx = other.x - mob.x
            val dz = other.z - mob.z
            dx * tx + dz * tz > 0.15
        }
    }
}

private fun kineticHitch(mob: Mob): ShaftHitchEntity? {
    if (mob.level().isClientSide || !mob.isAlive) return null
    val holder = (mob as? Leashable)?.leashHolder ?: return null
    val hitch = holder as? ShaftHitchEntity ?: return null
    if (hitch.fenceAnchor != null) return null
    return hitch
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
