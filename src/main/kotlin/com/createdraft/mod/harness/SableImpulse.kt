package com.createdraft.mod.harness

import com.createdraft.mod.CreateDraftMod
import dev.ryanhcode.sable.Sable
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData
import dev.ryanhcode.sable.sublevel.ClientSubLevel
import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import org.joml.Vector3d

/**
 * Единственное место, где этот мод зовёт физику Sable.
 *
 * Имена сверены с исходниками `sable-neoforge-1.21.1-2.0.6-sources.jar`
 * и совпадают с prior-art из исследования (Create: Towed / RigidBodyHandle):
 * - [RigidBodyHandle.of]
 * - [RigidBodyHandle.applyImpulseAtPoint] — точка в координатах плота, вектор силы в локальных осях
 * - [RigidBodyHandle.getLinearVelocity] — мировая скорость тела, м/с
 * - [dev.ryanhcode.sable.sublevel.SubLevel.logicalPose] и `Pose3dc.transformNormalInverse(Vec3)`
 * - [Sable.HELPER.getContaining] и [Sable.HELPER.projectOutOfSubLevel]
 *
 * Импульс один раз за серверный тик, на первом [dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent]
 * после [net.neoforged.neoforge.event.tick.ServerTickEvent.Pre]. Физика Sable в начале `ServerLevel.tick`
 * делает несколько подшагов; если звать `applyImpulseAtPoint` на каждом, сила умножится на их число.
 * К этому моменту сущности текущего тика ещё не ходили, поэтому берётся движение прошлого тика.
 */
object SableImpulse {
    private var lastWarningAt: Long = 0L
    private val lastClientPoint = HashMap<Long, Vec3>()

    fun contraptionAt(level: Level, pos: BlockPos): ServerSubLevel? {
        return try {
            val found = Sable.HELPER.getContaining(level, pos)
            if (found is ServerSubLevel && !found.isRemoved) found else null
        } catch (error: Throwable) {
            warn(error)
            null
        }
    }

    fun worldDisplacement(entity: Entity): Vec3 {
        return try {
            val level = entity.level()
            val now = Sable.HELPER.projectOutOfSubLevel(level, entity.position())
            val prev = Sable.HELPER.projectOutOfSubLevel(level, Vec3(entity.xo, entity.yo, entity.zo))
            now.subtract(prev)
        } catch (error: Throwable) {
            warn(error)
            Vec3.ZERO
        }
    }

    /** Мировая скорость конструкции в блоках за тик. */
    fun bodyVelocityBlocksPerTick(subLevel: ServerSubLevel): Vec3 {
        return try {
            val handle = RigidBodyHandle.of(subLevel) ?: return Vec3.ZERO
            if (!handle.isValid) return Vec3.ZERO
            val metersPerSecond = handle.getLinearVelocity(Vector3d())
            Vec3(metersPerSecond.x / 20.0, metersPerSecond.y / 20.0, metersPerSecond.z / 20.0)
        } catch (error: Throwable) {
            warn(error)
            Vec3.ZERO
        }
    }

    fun toLocalDirection(subLevel: ServerSubLevel, worldDirection: Vec3): Vec3 {
        return try {
            subLevel.logicalPose().transformNormalInverse(worldDirection)
        } catch (error: Throwable) {
            warn(error)
            Vec3.ZERO
        }
    }

    /**
     * The knot may already be stored in plot coordinates, or it may be a world
     * position. Keep the reading that sits near the center of mass. A point in
     * the other space is hundreds of blocks out and would throw the ship.
     */
    fun plotAnchor(subLevel: ServerSubLevel, raw: Vec3): Vec3? {
        val mass = subLevel.massTracker
        if (mass.isInvalid) return null
        val center = mass.centerOfMass ?: return null
        fun near(point: Vec3): Boolean {
            val dx = point.x - center.x()
            val dy = point.y - center.y()
            val dz = point.z - center.z()
            return dx * dx + dy * dy + dz * dz <= 256.0 * 256.0
        }
        if (near(raw)) return raw
        val world = try {
            Sable.HELPER.projectOutOfSubLevel(subLevel.level, raw)
        } catch (error: Throwable) {
            warn(error)
            raw
        }
        val fromWorld = subLevel.logicalPose().transformPositionInverse(world)
        if (near(fromWorld)) return fromWorld
        val fromRaw = subLevel.logicalPose().transformPositionInverse(raw)
        return if (near(fromRaw)) fromRaw else null
    }

    /**
     * Точка поводка в координатах мира. Узел на плоте хранится в координатах
     * плота, и вычитание его из позиции моба даёт тысячи блоков вместо поводка.
     */
    fun worldPoint(level: Level, point: Vec3): Vec3 {
        return try {
            val server = level as? ServerLevel
            if (server != null) {
                val block = BlockPos.containing(point)
                val container = ServerSubLevelContainer.getContainer(server) ?: return point
                if (container.inBounds(block)) {
                    val sub = container.getPlot(ChunkPos(block))?.subLevel as? ServerSubLevel
                    if (sub != null && !sub.isRemoved) return sub.logicalPose().transformPosition(point)
                }
            }
            Sable.HELPER.projectOutOfSubLevel(level, point)
        } catch (error: Throwable) {
            warn(error)
            point
        }
    }

    /**
     * Скорость корабля в осях плота, блоки за тик.
     * Колесо на конструкции крутится от этой скорости, а не от потока воды.
     */
    fun localShipVelocity(level: Level, pos: BlockPos): Vec3 {
        return try {
            val sub = (level as? ServerSubLevel)?.takeIf { !it.isRemoved }
                ?: contraptionAt(level, pos)
                ?: return Vec3.ZERO
            toLocalDirection(sub, worldVelocityAt(sub, pos))
        } catch (error: Throwable) {
            warn(error)
            Vec3.ZERO
        }
    }

    /**
     * Сдвиг точки блока за клиентский тик, в осях плота.
     * Линейная скорость тела на клиенте часто нулевая: корабль едет интерполированной позой.
     * Скачок больше двух блоков — телепорт, а не ход, и колесо от него не крутится.
     */
    fun clientLocalDelta(blockEntity: net.minecraft.world.level.block.entity.BlockEntity): Vec3? {
        return try {
            val containing = Sable.HELPER.getContaining(blockEntity)
            val sub = containing ?: (blockEntity.level as? ClientSubLevel) ?: return null
            if (sub.isRemoved) return null
            val local = Vec3.atCenterOf(blockEntity.blockPos)
            val pose = (sub as? ClientSubLevel)?.renderPose() ?: sub.logicalPose()
            val world = pose.transformPosition(local)
            val key = (System.identityHashCode(sub).toLong() shl 32) xor (blockEntity.blockPos.asLong() and 0xffffffffL)
            val previous = lastClientPoint.put(key, world)
            if (lastClientPoint.size > 4096) lastClientPoint.clear()
            if (previous == null) return null
            val delta = pose.transformNormalInverse(world.subtract(previous))
            if (delta.lengthSqr() > 4.0) null else delta
        } catch (error: Throwable) {
            warn(error)
            null
        }
    }

    fun applyPull(
        subLevel: ServerSubLevel,
        worldAnchor: Vec3,
        localDirection: Vec3,
        deltaV: Double,
        liftFraction: Double = 0.0,
        impulseCap: Double = 80.0,
    ) {
        try {
            if (subLevel.isRemoved || !deltaV.isFinite() || deltaV <= 0.0) return
            val length = localDirection.length()
            if (!length.isFinite() || length < 1.0e-6) return
            val unit = localDirection.scale(1.0 / length)
            val mass = subLevel.massTracker
            if (mass.isInvalid) return
            val inverseMass = mass.inverseMass
            if (!inverseMass.isFinite() || inverseMass <= 1.0e-8) return
            val plot = plotAnchor(subLevel, worldAnchor)
            var inverse = inverseMass
            if (plot != null) {
                val normal = mass.getInverseNormalMass(
                    Vector3d(plot.x, plot.y, plot.z),
                    Vector3d(unit.x, unit.y, unit.z),
                )
                if (normal.isFinite() && normal > 1.0e-8 && normal < 2.0) inverse = normal
            }
            val cap = if (impulseCap.isFinite() && impulseCap > 0.0) impulseCap else 80.0
            val impulse = (deltaV / inverse).coerceIn(0.0, cap)
            val handle = RigidBodyHandle.of(subLevel) ?: return
            if (!handle.isValid) return
            try {
                wake(handle)
            } catch (_: Throwable) {
            }
            if (plot != null && inverse != inverseMass) {
                handle.applyImpulseAtPoint(plot, unit.scale(impulse))
            } else {
                handle.applyLinearImpulse(Vector3d(unit.x * impulse, unit.y * impulse, unit.z * impulse))
            }
            if (liftFraction > 0.0 && liftFraction.isFinite()) {
                val support = supportImpulse(subLevel, liftFraction.coerceIn(0.0, 16.0))
                if (support.lengthSquared() > 1.0e-8) handle.applyLinearImpulse(support)
            }
        } catch (error: Throwable) {
            warn(error)
        }
    }

    /**
     * Импульс против тяжести за один тик, в локальных осях плота.
     * Тяга поводка сама по себе меньше веса почти любого корабля, поэтому вверх он не едет.
     * Эта добавка вес снимает и в потолок тяги не входит: набор высоты остаётся у поводка.
     */
    private fun supportImpulse(subLevel: ServerSubLevel, fraction: Double): Vector3d {
        val inverse = subLevel.massTracker.inverseMass
        if (!inverse.isFinite() || inverse <= 1.0e-8) return Vector3d()
        val gravity = try {
            DimensionPhysicsData.getGravity(subLevel.level)
        } catch (error: Throwable) {
            warn(error)
            Vector3d(0.0, -11.0, 0.0)
        }
        if (!gravity.x.isFinite() || !gravity.y.isFinite() || !gravity.z.isFinite()) return Vector3d()
        val mass = 1.0 / inverse
        val world = Vec3(-gravity.x, -gravity.y, -gravity.z).scale(mass * fraction / 20.0)
        val local = toLocalDirection(subLevel, world)
        return Vector3d(local.x, local.y, local.z)
    }

    /** Скорость точки блока: ход центра масс плюс вращение вокруг него. Блоки за тик, в мире. */
    private fun worldVelocityAt(subLevel: ServerSubLevel, pos: BlockPos): Vec3 {
        val linear = bodyVelocityBlocksPerTick(subLevel)
        return try {
            val handle = RigidBodyHandle.of(subLevel) ?: return linear
            if (!handle.isValid) return linear
            val spin = handle.getAngularVelocity(Vector3d())
            if (spin.lengthSquared() < 1.0e-8) return linear
            val center = subLevel.massTracker.centerOfMass ?: return linear
            val pose = subLevel.logicalPose()
            val worldCenter = pose.transformPosition(Vec3(center.x(), center.y(), center.z()))
            val worldBlock = pose.transformPosition(Vec3.atCenterOf(pos))
            val offset = Vector3d(
                worldBlock.x - worldCenter.x,
                worldBlock.y - worldCenter.y,
                worldBlock.z - worldCenter.z,
            )
            val tangential = Vector3d()
            spin.cross(offset, tangential)
            linear.add(tangential.x / 20.0, tangential.y / 20.0, tangential.z / 20.0)
        } catch (error: Throwable) {
            warn(error)
            linear
        }
    }

    private fun wake(handle: RigidBodyHandle) {
        val bodyField = handle.javaClass.getDeclaredField("body")
        val systemField = handle.javaClass.getDeclaredField("physicsSystem")
        bodyField.isAccessible = true
        systemField.isAccessible = true
        val system = systemField.get(handle) ?: return
        val body = bodyField.get(handle) ?: return
        val pipeline = system.javaClass.getMethod("getPipeline").invoke(system) ?: return
        val wakeUp = pipeline.javaClass.methods.firstOrNull { it.name == "wakeUp" && it.parameterCount == 1 } ?: return
        wakeUp.invoke(pipeline, body)
    }

    fun applyLocalImpulse(subLevel: ServerSubLevel, plotAnchor: Vec3, localImpulse: Vec3) {
        try {
            if (subLevel.isRemoved) return
            if (!localImpulse.x.isFinite() || !localImpulse.y.isFinite() || !localImpulse.z.isFinite()) return
            val handle = RigidBodyHandle.of(subLevel) ?: return
            if (!handle.isValid) return
            handle.applyImpulseAtPoint(plotAnchor, localImpulse)
        } catch (error: Throwable) {
            warn(error)
        }
    }

    private fun warn(error: Throwable) {
        val now = System.currentTimeMillis()
        if (now - lastWarningAt < 10_000L) return
        lastWarningAt = now
        CreateDraftMod.LOGGER.warn(
            "Sable impulse failed. Physics calls live only in SableImpulse; prior-art name is RigidBodyHandle.applyImpulseAtPoint.",
            error,
        )
    }
}
