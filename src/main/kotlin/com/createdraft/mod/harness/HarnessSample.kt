package com.createdraft.mod.harness

import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.phys.Vec3
import java.util.UUID

data class HarnessSample(
    val mob: LivingEntity,
    val subLevel: ServerSubLevel,
    val anchor: Vec3,
    val uuid: UUID,
    val flying: Boolean,
    val inWater: Boolean,
    val typeId: String,
    val tagIds: Set<String>,
    val strengthAmplifier: Int?,
    val slownessAmplifier: Int?,
    val worldDx: Double,
    val worldDy: Double,
    val worldDz: Double,
)
