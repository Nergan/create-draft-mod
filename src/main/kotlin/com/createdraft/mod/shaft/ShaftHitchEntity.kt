package com.createdraft.mod.shaft

import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/**
 * Невидимая точка поводка на валу или шестерне. Ванильный узел садится только
 * на забор, поэтому свой узел нужен, чтобы поводок держался на блоке Create.
 */
class ShaftHitchEntity(type: EntityType<out ShaftHitchEntity>, level: Level) : Entity(type, level) {
    init {
        noPhysics = true
    }

    override fun defineSynchedData(builder: SynchedEntityData.Builder) = Unit

    override fun readAdditionalSaveData(tag: CompoundTag) = Unit

    override fun addAdditionalSaveData(tag: CompoundTag) = Unit

    override fun isPickable(): Boolean = false

    override fun tick() {
        super.tick()
        val level = level()
        if (level.isClientSide) return
        val pos = blockPosition()
        val state = level.getBlockState(pos)
        val key = BuiltInRegistries.BLOCK.getKey(state.block)
        if (!ShaftTargets.isDriveBlock(key.namespace, key.path)) {
            release()
            discard()
            return
        }
        val box = AABB(pos).inflate(12.0)
        var rpm = 0.0
        for (mob in level.getEntitiesOfClass(LivingEntity::class.java, box) { it is Leashable && it.leashHolder == this }) {
            val offset = mob.position().subtract(position())
            val motion = mob.deltaMovement
            rpm += ShaftDrive.rpm(offset.x, offset.z, motion.x, motion.z)
        }
        rpm = rpm.coerceIn(-ShaftDrive.MAX_RPM, ShaftDrive.MAX_RPM)
        ShaftTargets.set(level, pos, rpm)
        val blockEntity = level.getBlockEntity(pos)
        if (blockEntity != null) CreateKinetics.push(blockEntity, rpm.toFloat())
    }

    override fun remove(reason: RemovalReason) {
        if (!level().isClientSide) ShaftTargets.clear(level(), blockPosition())
        super.remove(reason)
    }

    private fun release() {
        val box = boundingBox.inflate(12.0)
        for (mob in level().getEntitiesOfClass(LivingEntity::class.java, box) { it is Leashable && it.leashHolder == this }) {
            (mob as Leashable).dropLeash(true, true)
        }
        ShaftTargets.clear(level(), blockPosition())
    }

    companion object {
        fun place(level: Level, anchor: Vec3): ShaftHitchEntity {
            val pos = net.minecraft.core.BlockPos.containing(anchor)
            val box = AABB(pos)
            val existing = level.getEntitiesOfClass(ShaftHitchEntity::class.java, box) { it.blockPosition() == pos }
            if (existing.isNotEmpty()) return existing[0]
            val hitch = ShaftHitchEntity(ModContent.SHAFT_HITCH.get(), level)
            hitch.setPos(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)
            level.addFreshEntity(hitch)
            return hitch
        }
    }
}
