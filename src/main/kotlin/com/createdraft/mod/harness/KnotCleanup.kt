package com.createdraft.mod.harness

import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity
import java.util.UUID

/**
 * Vanilla 1.21.1 leaves the fence knot in the world after the lead snaps.
 * On a Sable contraption that leftover knot is the "lead still tied" model.
 */
object KnotCleanup {
    private val lastKnot = HashMap<UUID, LeashFenceKnotEntity>()

    fun watch(mob: LivingEntity) {
        if (mob.level().isClientSide || mob !is Leashable) return
        if (!mob.isAlive) {
            lastKnot.remove(mob.uuid)
            return
        }
        val holder = mob.leashHolder
        if (holder is LeashFenceKnotEntity) {
            lastKnot[mob.uuid] = holder
            return
        }
        val previous = lastKnot.remove(mob.uuid) ?: return
        discardIfEmpty(previous)
    }

    private fun discardIfEmpty(knot: LeashFenceKnotEntity) {
        if (!knot.isAlive) return
        val stillHeld = knot.level().getEntitiesOfClass(Entity::class.java, knot.boundingBox.inflate(24.0)) {
            it is Leashable && it.leashHolder == knot
        }
        if (stillHeld.isEmpty()) knot.discard()
    }
}
