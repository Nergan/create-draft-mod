package com.createdraft.mod.harness

import com.createdraft.mod.CreateDraftMod
import dev.ryanhcode.sable.Sable
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle
import dev.ryanhcode.sable.sublevel.ServerSubLevel
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.Entity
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

    fun applyPull(subLevel: ServerSubLevel, worldAnchor: Vec3, localDirection: Vec3, deltaV: Double) {
        try {
            if (subLevel.isRemoved || !deltaV.isFinite() || deltaV <= 0.0) return
            val length = localDirection.length()
            if (!length.isFinite() || length < 1.0e-6) return
            val unit = localDirection.scale(1.0 / length)
            val plot = plotAnchor(subLevel, worldAnchor) ?: return
            val mass = subLevel.massTracker
            if (mass.isInvalid) return
            val inverse = mass.getInverseNormalMass(
                Vector3d(plot.x, plot.y, plot.z),
                Vector3d(unit.x, unit.y, unit.z),
            )
            if (!inverse.isFinite() || inverse <= 1.0e-8) return
            val impulse = (deltaV / inverse).coerceIn(0.0, 80.0)
            applyLocalImpulse(subLevel, plot, unit.scale(impulse))
        } catch (error: Throwable) {
            warn(error)
        }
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
