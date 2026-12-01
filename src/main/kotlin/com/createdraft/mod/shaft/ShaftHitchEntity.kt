package com.createdraft.mod.shaft

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.Leashable
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Невидимая точка поводка на валу или шестерне. Ванильный узел садится только
 * на забор, поэтому свой узел нужен, чтобы поводок держался на блоке Create.
 */
class ShaftHitchEntity(type: EntityType<out ShaftHitchEntity>, level: Level) : Entity(type, level) {
    init {
        noPhysics = true
        isInvisible = true
        isInvulnerable = true
        setSilent(true)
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
            removeFromWorld(touchKinetics = false)
            return
        }
        var rpm = 0.0
        for (mob in leashed()) {
            val walker = mob as? Mob
            if (walker != null) ShaftOrbit.ensureGoal(walker)
            val offset = mob.position().subtract(position())
            val motion = mob.deltaMovement
            val direction = ModAttachments.getOrCreate(mob).orbitSign
            rpm += ShaftDrive.orbitRpm(offset.x, offset.z, motion.x, motion.z, direction)
            if (walker != null && walker.controllingPassenger == null) trail(level as ServerLevel, walker, direction)
        }
        rpm = rpm.coerceIn(-ShaftDrive.MAX_RPM, ShaftDrive.MAX_RPM)
        val before = ShaftTargets.rpm(level.dimension().location(), pos)
        ShaftTargets.set(level, pos, rpm)
        val after = ShaftTargets.rpm(level.dimension().location(), pos)
        val blockEntity = level.getBlockEntity(pos)
        if (blockEntity != null) CreateKinetics.push(blockEntity, rpm.toFloat(), before != after)
    }

    /** Снимает поводки и возвращает предмет. Сам узел не удаляет. */
    fun unleash(): Boolean {
        val mobs = leashed()
        if (mobs.isEmpty()) return false
        for (mob in mobs) {
            (mob as Leashable).dropLeash(true, true)
        }
        return true
    }

    /**
     * Убирает узел. Кинетику трогаем только когда блок остаётся в мире:
     * setSpeed во время слома заставляет клиент Create оставить фантом блока.
     */
    fun removeFromWorld(touchKinetics: Boolean) {
        if (isRemoved) return
        unleash()
        val pos = blockPosition()
        val level = level()
        ShaftTargets.clear(level, pos)
        if (touchKinetics) {
            val state = level.getBlockState(pos)
            val key = BuiltInRegistries.BLOCK.getKey(state.block)
            if (ShaftTargets.isDriveBlock(key.namespace, key.path)) {
                val blockEntity = level.getBlockEntity(pos)
                if (blockEntity != null) CreateKinetics.stop(blockEntity, send = true)
            }
        }
        discard()
    }

    override fun remove(reason: RemovalReason) {
        if (!level().isClientSide) ShaftTargets.clear(level(), blockPosition())
        super.remove(reason)
    }

    private fun leashed(): List<LivingEntity> {
        val box = AABB(blockPosition()).inflate(12.0)
        return level().getEntitiesOfClass(LivingEntity::class.java, box) { it is Leashable && it.leashHolder == this }
    }

    private fun trail(level: ServerLevel, mob: Mob, direction: Int) {
        if (tickCount % 2 != 0) return
        val offset = mob.position().subtract(position())
        var angle = atan2(offset.z, offset.x)
        if (!angle.isFinite() || hypot(offset.x, offset.z) < 0.2) angle = 0.0
        val step = if (direction < 0) -0.35 else 0.35
        for (index in 0..6) {
            val (x, z) = ShaftDrive.ringPoint(angle + step * index)
            level.sendParticles(ParticleTypes.END_ROD, this.x + x, this.y - 0.15, this.z + z, 1, 0.0, 0.0, 0.0, 0.0)
        }
    }

    companion object {
        fun find(level: Level, pos: BlockPos): ShaftHitchEntity? {
            return level.getEntitiesOfClass(ShaftHitchEntity::class.java, AABB(pos)) { it.blockPosition() == pos }
                .firstOrNull()
        }

        fun place(level: Level, anchor: Vec3): ShaftHitchEntity {
            val pos = BlockPos.containing(anchor)
            val existing = find(level, pos)
            if (existing != null) return existing
            val hitch = ShaftHitchEntity(ModContent.SHAFT_HITCH.get(), level)
            hitch.setPos(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)
            level.addFreshEntity(hitch)
            return hitch
        }
    }
}
