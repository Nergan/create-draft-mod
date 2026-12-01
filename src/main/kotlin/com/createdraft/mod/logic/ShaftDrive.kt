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
    /** How far ahead on the circle the mob aims, in radians. */
    const val ORBIT_LEAD = 0.8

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
    fun orbitOffset(offsetX: Double, offsetZ: Double, direction: Int, radius: Double = ORBIT_RADIUS): Pair<Double, Double> {
        val ring = if (radius.isFinite()) radius.coerceIn(MIN_RADIUS, 5.0) else ORBIT_RADIUS
        val angle = atan2(offsetZ, offsetX)
        val lead = if (direction < 0) -ORBIT_LEAD else ORBIT_LEAD
        val next = (if (angle.isFinite()) angle else 0.0) + lead
        return cos(next) * ring to sin(next) * ring
    }

    /** Точка окружности в плоскости вала. Угол ноль — это +X. */
    fun ringPoint(angle: Double, radius: Double = ORBIT_RADIUS): Pair<Double, Double> {
        val ring = if (radius.isFinite()) radius.coerceIn(MIN_RADIUS, 5.0) else ORBIT_RADIUS
        val safe = if (angle.isFinite()) angle else 0.0
        return cos(safe) * ring to sin(safe) * ring
    }

    /**
     * Обороты от реального обхода. Если моб уже у кольца и идёт, но касательная
     * скорость теряется в шуме пути, берётся заданное направление.
     */
    fun orbitRpm(
        offsetX: Double,
        offsetZ: Double,
        velocityX: Double,
        velocityZ: Double,
        direction: Int,
    ): Double {
        val actual = rpm(offsetX, offsetZ, velocityX, velocityZ)
        if (abs(actual) >= 0.5) return actual
        if (!offsetX.isFinite() || !offsetZ.isFinite() || !velocityX.isFinite() || !velocityZ.isFinite()) return 0.0
        val radius = hypot(offsetX, offsetZ)
        val speed = hypot(velocityX, velocityZ)
        if (abs(radius - ORBIT_RADIUS) > 1.25 || speed < 0.02) return 0.0
        return commandedRpm(radius, speed, direction)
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
