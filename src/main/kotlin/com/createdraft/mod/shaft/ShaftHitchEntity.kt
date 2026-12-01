package com.createdraft.mod.shaft

import com.createdraft.mod.attach.ModAttachments
import com.createdraft.mod.config.DraftServerConfig
import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.DustParticleOptions
import net.minecraft.world.level.block.state.properties.BlockStateProperties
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
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Точка поводка. На валу и шестерне она стоит в блоке. На заборе помнит сам блок:
 * сборка уносит забор в плот, а точка остаётся в мире на его текущем месте.
 * Узел поводка рисуется на грани блока, снаружи текстуры механизма.
 */
class ShaftHitchEntity(type: EntityType<out ShaftHitchEntity>, level: Level) : Entity(type, level) {
    /** Блок забора, к которому привязан поводок. Пусто для вала и шестерни. */
    var fenceAnchor: BlockPos? = null
    private var absentFenceTicks = 0

    init {
        noPhysics = true
        noCulling = true
        isInvisible = false
        isInvulnerable = true
        setSilent(true)
    }

    override fun defineSynchedData(builder: SynchedEntityData.Builder) = Unit

    override fun readAdditionalSaveData(tag: CompoundTag) {
        if (!tag.contains("FenceX")) return
        fenceAnchor = BlockPos(tag.getInt("FenceX"), tag.getInt("FenceY"), tag.getInt("FenceZ"))
        com.createdraft.mod.harness.FenceFollow.track(this)
    }

    override fun addAdditionalSaveData(tag: CompoundTag) {
        val anchor = fenceAnchor ?: return
        tag.putInt("FenceX", anchor.x)
        tag.putInt("FenceY", anchor.y)
        tag.putInt("FenceZ", anchor.z)
    }

    override fun isPickable(): Boolean = false

    override fun getRopeHoldPosition(partial: Float): Vec3 {
        val base = Vec3(
            Mth.lerp(partial.toDouble(), xo, x),
            Mth.lerp(partial.toDouble(), yo, y),
            Mth.lerp(partial.toDouble(), zo, z),
        )
        return base.add(holdOffset())
    }

    /** Сдвиг узла и конца верёвки. На заборе узел в центре блока, на механизме — на ободе. */
    fun holdOffset(): Vec3 {
        if (fenceAnchor != null) return Vec3.ZERO
        return faceTowardMob()
    }

    /**
     * Корабль, на заборе которого висит этот поводок.
     * Вал в обычном мире корабль не тянет.
     */
    fun ship(): dev.ryanhcode.sable.sublevel.ServerSubLevel? {
        val anchor = fenceAnchor ?: return null
        val level = level() as? ServerLevel ?: return null
        return try {
            val container = dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer.getContainer(level) ?: return null
            if (!container.inBounds(anchor)) return null
            val sub = container.getPlot(net.minecraft.world.level.ChunkPos(anchor))?.subLevel
                as? dev.ryanhcode.sable.sublevel.ServerSubLevel
            if (sub != null && !sub.isRemoved) sub else null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Ставит точку в мировую позицию забора. Пока блока не видно, позицию не трогает:
     * сборка на один момент убирает блок, и рвать поводок в этот момент нельзя.
     */
    fun snapToAnchor() {
        val anchor = fenceAnchor ?: return
        val level = level() as? ServerLevel ?: return
        if (isRemoved) return
        val world = com.createdraft.mod.harness.FenceFollow.worldCenter(level, anchor) ?: return
        absentFenceTicks = 0
        setPos(world.x, world.y, world.z)
    }

    override fun tick() {
        super.tick()
        val level = level()
        if (level.isClientSide) return
        if (fenceAnchor != null) {
            com.createdraft.mod.harness.FenceFollow.track(this)
            val anchor = fenceAnchor ?: return
            var world = com.createdraft.mod.harness.FenceFollow.worldCenter(level as ServerLevel, anchor)
            if (world == null) {
                val next = com.createdraft.mod.harness.FenceFollow.rebind(level as ServerLevel, anchor)
                if (next != null) {
                    fenceAnchor = next
                    world = com.createdraft.mod.harness.FenceFollow.worldCenter(level as ServerLevel, next)
                }
            }
            if (world == null) {
                absentFenceTicks++
                if (absentFenceTicks > 40) removeFromWorld(touchKinetics = false)
                return
            }
            absentFenceTicks = 0
            setPos(world.x, world.y, world.z)
            return
        }
        val pos = blockPosition()
        val state = level.getBlockState(pos)
        val key = BuiltInRegistries.BLOCK.getKey(state.block)
        if (!ShaftTargets.isDriveBlock(key.namespace, key.path)) {
            removeFromWorld(touchKinetics = false)
            return
        }
        val parts = ArrayList<Double>()
        val mobs = leashed()
        for (mob in mobs) {
            val walker = mob as? Mob
            if (walker != null) ShaftOrbit.ensureGoal(walker)
            val previous = atan2(mob.zo - z, mob.xo - x)
            val current = atan2(mob.z - z, mob.x - x)
            val previousRadius = hypot(mob.xo - x, mob.zo - z)
            val currentRadius = hypot(mob.x - x, mob.z - z)
            val measured = if (previousRadius > 0.4 && currentRadius > 0.4) {
                ShaftDrive.angleRpm(previous, current)
            } else {
                0.0
            }
            val direction = ModAttachments.getOrCreate(mob).orbitSign
            parts.add(ShaftDrive.driveRpm(abs(measured), direction))
            if (walker != null && walker.controllingPassenger == null) trail(level as ServerLevel, walker, direction)
        }
        if (ShaftDrive.opposed(parts)) {
            CreateKinetics.collide(level, pos)
            return
        }
        val rpm = ShaftDrive.teamRpm(parts, DraftServerConfig.snapshot().shaftSpeed)
        val blockEntity = level.getBlockEntity(pos)
        if (blockEntity != null) CreateKinetics.sync(level, pos, blockEntity, rpm, mobs.size)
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
        if (fenceAnchor == null) ShaftTargets.clear(level, pos)
        if (touchKinetics) {
            val state = level.getBlockState(pos)
            val key = BuiltInRegistries.BLOCK.getKey(state.block)
            if (ShaftTargets.isDriveBlock(key.namespace, key.path)) {
                val blockEntity = level.getBlockEntity(pos)
                if (blockEntity != null) CreateKinetics.release(blockEntity)
            }
        }
        discard()
    }

    override fun remove(reason: RemovalReason) {
        if (!level().isClientSide && fenceAnchor == null) ShaftTargets.clear(level(), blockPosition())
        super.remove(reason)
    }

    /**
     * Конец верёвки на ободе, в плоскости вращения. Сдвиг к груди моба поднимал
     * узел над блоком, который стоит на шестерне.
     */
    private fun faceTowardMob(): Vec3 {
        val reach = holdReach()
        val axis = rotationAxis()
        val mob = leashed().minByOrNull { it.distanceToSqr(this) }
        var dx = if (mob == null) 1.0 else mob.x - x
        var dy = if (mob == null) 0.0 else mob.y + mob.bbHeight * 0.5 - y
        var dz = if (mob == null) 0.0 else mob.z - z
        when (axis) {
            Direction.Axis.X -> dx = 0.0
            Direction.Axis.Y -> dy = 0.0
            Direction.Axis.Z -> dz = 0.0
        }
        val length = sqrt(dx * dx + dy * dy + dz * dz)
        if (length < 1.0e-4) {
            return when (axis) {
                Direction.Axis.X -> Vec3(0.0, 0.0, reach)
                Direction.Axis.Z -> Vec3(reach, 0.0, 0.0)
                else -> Vec3(reach, 0.0, 0.0)
            }
        }
        return Vec3(dx / length * reach, dy / length * reach, dz / length * reach)
    }

    private fun rotationAxis(): Direction.Axis {
        val state = level().getBlockState(blockPosition())
        if (state.hasProperty(BlockStateProperties.AXIS)) return state.getValue(BlockStateProperties.AXIS)
        if (state.hasProperty(BlockStateProperties.FACING)) return state.getValue(BlockStateProperties.FACING).axis
        return Direction.Axis.Y
    }

    private fun holdReach(): Double {
        val path = BuiltInRegistries.BLOCK.getKey(level().getBlockState(blockPosition()).block).path
        return when (path) {
            "large_cogwheel" -> 1.0
            "cogwheel" -> 0.5
            else -> 0.375
        }
    }

    private fun leashed(): List<LivingEntity> {
        val box = AABB(blockPosition()).inflate(12.0)
        return level().getEntitiesOfClass(LivingEntity::class.java, box) { it is Leashable && it.leashHolder == this }
    }

    private fun trail(level: ServerLevel, mob: Mob, direction: Int) {
        if (tickCount % 3 != 0) return
        val offset = mob.position().subtract(position())
        var angle = atan2(offset.z, offset.x)
        if (!angle.isFinite() || hypot(offset.x, offset.z) < 0.2) angle = 0.0
        val step = if (direction < 0) -0.45 else 0.45
        val dust = DustParticleOptions(TRAIL_COLOR, 0.45f)
        for (index in 0..4) {
            val (x, z) = ShaftDrive.ringPoint(angle + step * index)
            level.sendParticles(dust, this.x + x, this.y - 0.2, this.z + z, 1, 0.0, 0.0, 0.0, 0.0)
        }
    }

    companion object {
        private val TRAIL_COLOR = Vector3f(0.82f, 0.9f, 0.78f)

        fun find(level: Level, pos: BlockPos): ShaftHitchEntity? {
            return level.getEntitiesOfClass(ShaftHitchEntity::class.java, AABB(pos)) { it.blockPosition() == pos }
                .firstOrNull()
        }

        fun placeFence(level: Level, pos: BlockPos): ShaftHitchEntity {
            val existing = com.createdraft.mod.harness.FenceFollow.find(level, pos)
            if (existing != null) return existing
            val hitch = ShaftHitchEntity(ModContent.SHAFT_HITCH.get(), level)
            hitch.fenceAnchor = pos
            hitch.setPos(pos.x + 0.5, pos.y + 0.5, pos.z + 0.5)
            level.addFreshEntity(hitch)
            com.createdraft.mod.harness.FenceFollow.track(hitch)
            return hitch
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
