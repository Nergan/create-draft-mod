package com.createdraft.mod.logic

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Обороты вала от моба, который ходит вокруг него. Без Minecraft и без Create:
 * так формулу проверяет обычный тест.
 *
 * Скорость моба — блоки за тик. Знак берётся из обхода: против часовой, если
 * смотреть сверху, даёт положительные обороты.
 */
object ShaftDrive {
    const val MIN_RADIUS = 0.75
    const val ORBIT_RADIUS = 3.0
    const val MAX_RPM = 256.0
    const val STOPPED = 1.0e-4
    /**
     * How far ahead on the circle the mob aims, in radians.
     * A short lead keeps the body on the ring instead of cutting a chord inside it.
     */
    const val ORBIT_LEAD = 0.22
    /** A bigger step than this in one tick is a teleport, not a walk. */
    const val MAX_STEP_RADIANS = 0.35

    /** Вклад в сеть Create на один оборот в минуту. На 16 об/мин это 256 SU. */
    const val STRESS_CAPACITY = 16.0f

    val BLOCKS = setOf("shaft", "cogwheel", "large_cogwheel")

    fun rpm(offsetX: Double, offsetZ: Double, velocityX: Double, velocityZ: Double): Double {
        if (!offsetX.isFinite() || !offsetZ.isFinite() || !velocityX.isFinite() || !velocityZ.isFinite()) {
            return 0.0
        }
        val radius = hypot(offsetX, offsetZ)
        if (radius < MIN_RADIUS) return 0.0
        val tangent = (offsetX * velocityZ - offsetZ * velocityX) / radius
        if (!tangent.isFinite() || abs(tangent) < STOPPED) return 0.0
        val revolutionsPerMinute = tangent * 20.0 / (2.0 * PI * radius) * 60.0
        if (!revolutionsPerMinute.isFinite()) return 0.0
        return revolutionsPerMinute.coerceIn(-MAX_RPM, MAX_RPM)
    }

    /**
     * Point on the circle, ahead of the mob. [direction] above zero walks so
     * [rpm] comes out positive: from +X the next point is toward +Z.
     * Offsets are relative to the shaft.
     */
    fun orbitOffset(
        offsetX: Double,
        offsetZ: Double,
        direction: Int,
        radius: Double = ORBIT_RADIUS,
        lead: Double = ORBIT_LEAD,
    ): Pair<Double, Double> {
        val ring = if (radius.isFinite()) radius.coerceIn(MIN_RADIUS, 5.0) else ORBIT_RADIUS
        val angle = atan2(offsetZ, offsetX)
        val step = if (lead.isFinite()) lead.coerceIn(0.05, 1.2) else ORBIT_LEAD
        val signed = if (direction < 0) -step else step
        val next = (if (angle.isFinite()) angle else 0.0) + signed
        return cos(next) * ring to sin(next) * ring
    }

    /**
     * A step the mob can actually walk: about 1.35 blocks ahead on the ring.
     * A shorter target sits inside the mob, and the movement controller treats it as already there.
     */
    fun orbitAim(offsetX: Double, offsetZ: Double, direction: Int): Pair<Double, Double> {
        val radiusNow = hypot(offsetX, offsetZ)
        val angle = if (radiusNow < 0.2 || !offsetX.isFinite() || !offsetZ.isFinite()) 0.0 else atan2(offsetZ, offsetX)
        val sign = if (direction < 0) -1.0 else 1.0
        val next = (if (angle.isFinite()) angle else 0.0) + sign * (1.35 / ORBIT_RADIUS)
        return cos(next) * ORBIT_RADIUS to sin(next) * ORBIT_RADIUS
    }

    /** Точка окружности в плоскости вала. Угол ноль — это +X. */
    fun ringPoint(angle: Double, radius: Double = ORBIT_RADIUS): Pair<Double, Double> {
        val ring = if (radius.isFinite()) radius.coerceIn(MIN_RADIUS, 5.0) else ORBIT_RADIUS
        val safe = if (angle.isFinite()) angle else 0.0
        return cos(safe) * ring to sin(safe) * ring
    }

    /**
     * Revolutions per minute from the angle moved since the previous tick.
     * A mob that is stuck does not change angle, so the shaft stops with it.
     * The sign is the walk: increasing atan2 (toward +Z from +X) is positive.
     */
    fun angleRpm(previous: Double, current: Double): Double {
        if (!previous.isFinite() || !current.isFinite()) return 0.0
        var delta = current - previous
        if (delta > PI) delta -= 2.0 * PI
        if (delta < -PI) delta += 2.0 * PI
        if (abs(delta) < STOPPED || abs(delta) > MAX_STEP_RADIANS) return 0.0
        val revolutionsPerMinute = delta * 20.0 / (2.0 * PI) * 60.0
        if (!revolutionsPerMinute.isFinite()) return 0.0
        return revolutionsPerMinute.coerceIn(-MAX_RPM, MAX_RPM)
    }

    /** Revolutions per minute if the mob walks [blocksPerTick] along the circle. */
    fun commandedRpm(radius: Double, blocksPerTick: Double, direction: Int): Double {
        if (!radius.isFinite() || !blocksPerTick.isFinite()) return 0.0
        val ring = radius.coerceAtLeast(MIN_RADIUS)
        val speed = abs(blocksPerTick).coerceAtMost(1.0)
        if (speed < STOPPED) return 0.0
        val sign = if (direction < 0) -1.0 else 1.0
        val revolutionsPerMinute = sign * speed * 20.0 / (2.0 * PI * ring) * 60.0
        if (!revolutionsPerMinute.isFinite()) return 0.0
        return revolutionsPerMinute.coerceIn(-MAX_RPM, MAX_RPM)
    }
}
