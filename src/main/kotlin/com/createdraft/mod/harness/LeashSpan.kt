package com.createdraft.mod.harness

import dev.ryanhcode.sable.Sable
import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.Leashable
import net.minecraft.world.phys.Vec3
import kotlin.math.abs

/**
 * Поводок между миром и плотом меряется по спроецированным точкам.
 * Сырое расстояние до узла на плоте больше десяти блоков, и ваниль рвёт поводок.
 */
object LeashSpan {
    fun redirect(entity: Entity): Boolean {
        if (entity.level().isClientSide || entity !is Leashable) return false
        val holder = entity.leashHolder ?: return false
        if (holder is com.createdraft.mod.shaft.ShaftHitchEntity) {
            holder.snapToAnchor()
            if (holder.fenceAnchor == null) {
                if (!entity.isAlive || !holder.isAlive || holder.level() != entity.level()) return true
                val raw = entity.position().distanceTo(holder.position())
                // Круг радиуса 3. Ваниль с шести блоков сматывает моба к блоку и сбивает шаг.
                return !raw.isFinite() || raw <= 10.0
            }
            if (holder.ship() != null) {
                if (!entity.isAlive || !holder.isAlive || holder.level() != entity.level()) return true
                val mobWorld = SableImpulse.worldPoint(entity.level(), entity.position())
                val holdWorld = SableImpulse.worldPoint(holder.level(), holder.position())
                val projected = mobWorld.distanceTo(holdWorld)
                // Ваниль на шести блоках дёргает моба к узлу, а на десяти рвёт поводок.
                // Корабль ещё разгоняется, поэтому поводок держим дальше и без рывка.
                return !projected.isFinite() || projected <= 32.0
            }
        }
        if (!entity.isAlive || !holder.isAlive || holder.level() != entity.level()) return false
        val mobWorld = SableImpulse.worldPoint(entity.level(), entity.position())
        val holdWorld = SableImpulse.worldPoint(holder.level(), holder.position())
        val raw = entity.position().distanceTo(holder.position())
        val projected = mobWorld.distanceTo(holdWorld)
        if (!projected.isFinite() || abs(raw - projected) < 0.25) return false
        if (projected > 10.0) return false
        if (projected > 6.0) elastic(entity, mobWorld, holdWorld, projected)
        return true
    }

    private fun elastic(mob: Entity, mobWorld: Vec3, holdWorld: Vec3, distance: Double) {
        val dx = (holdWorld.x - mobWorld.x) / distance
        val dy = (holdWorld.y - mobWorld.y) / distance
        val dz = (holdWorld.z - mobWorld.z) / distance
        var add = Vec3(
            Math.copySign(dx * dx * 0.4, dx),
            Math.copySign(dy * dy * 0.4, dy),
            Math.copySign(dz * dz * 0.4, dz),
        )
        val sub = Sable.HELPER.getContaining(mob) as? ServerSubLevel
        if (sub != null) add = sub.logicalPose().transformNormalInverse(add)
        mob.deltaMovement = mob.deltaMovement.add(add)
    }
}
