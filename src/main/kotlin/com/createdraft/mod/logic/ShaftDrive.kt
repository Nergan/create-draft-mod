package com.createdraft.mod.logic

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Обороты вала от моба, который ходит вокруг него. Без Minecraft и без Create:
 * так формулу проверяет обычный тест.
 *
 * Скорость моба — блоки за тик. Знак берётся из обхода: против часовой, если
 * смотреть сверху, даёт положительные обороты.
 */
object ShaftDrive {
    const val MIN_RADIUS = 0.75
    const val MAX_RPM = 256.0
    const val STOPPED = 1.0e-4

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
}
