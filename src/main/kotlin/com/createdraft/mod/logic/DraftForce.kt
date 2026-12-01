package com.createdraft.mod.logic

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Формулы тяги, усталости и отбора мобов. Без Minecraft, чтобы их можно было
 * посчитать тестами, не запуская игру.
 */
object DraftForce {
    const val MIN_SPEED = 1.0e-4
    const val CRUISE_MOTION = 0.02
    /** Slower than this is noise from a standing mob, not a pull. */
    const val PULL_MIN_SPEED = 0.05
    /** Faster than this is a teleport or a packet jump, not a step. */
    const val PULL_MAX_SPEED = 1.5
    const val PULL_WALK = 0.2
    const val PULL_REFERENCE = 40.0
    /** Blocks per tick a strength of [PULL_REFERENCE] may add to the contraption. */
    const val PULL_DELTA_V = 0.03
    /** Closer than this, the lead is slack and the contraption is not pulled. */
    const val LEASH_SLACK = 3.0
    /** At this distance the pull reaches the strength cap. The lead breaks at 10. */
    const val LEASH_FULL = 7.0
    const val TENSION_DELTA = 0.12
    /** Impulse cap for one lead at pull_multiplier 1. A heavier ship needs a higher multiplier. */
    const val PULL_IMPULSE_CAP = 80.0
    const val PULL_SCALE_MAX = 16.0

    val DEFAULT_STRENGTH_LINES: List<String> = listOf(
        "minecraft:horse=140",
        "minecraft:donkey=100",
        "minecraft:mule=110",
        "minecraft:camel=150",
        "minecraft:skeleton_horse=140",
        "minecraft:zombie_horse=120",
        "minecraft:pig=45",
        "minecraft:strider=60",
        "minecraft:cow=70",
        "minecraft:mooshroom=70",
        "minecraft:wolf=25",
    )

    data class Vec(val x: Double, val y: Double, val z: Double) {
        fun length(): Double = sqrt(x * x + y * y + z * z)
    }

    data class StrengthRule(val tag: Boolean, val id: String, val strength: Double)

    data class ParsedRules(val rules: List<StrengthRule>, val skipped: Int)

    data class FatigueTick(
        val workTicks: Int,
        val restTicks: Int,
        val applyForce: Boolean,
        val restStarted: Boolean,
    )

    fun speed(x: Double, y: Double, z: Double): Double = sqrt(x * x + y * y + z * z)

    fun parseRules(lines: List<String>): ParsedRules {
        val rules = ArrayList<StrengthRule>()
        var skipped = 0
        for (line in lines) {
            val rule = parseRule(line)
            if (rule == null) {
                if (line.isNotBlank() && !line.trim().startsWith("//")) skipped++
            } else {
                rules.add(rule)
            }
        }
        return ParsedRules(rules, skipped)
    }

    fun parseRule(line: String): StrengthRule? {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("//")) return null
        val tag = trimmed.startsWith("#")
        val body = if (tag) trimmed.substring(1).trim() else trimmed
        val eq = body.lastIndexOf('=')
        if (eq <= 0 || eq == body.length - 1) return null
        val id = body.substring(0, eq).trim()
        val number = body.substring(eq + 1).trim().toDoubleOrNull() ?: return null
        if (!number.isFinite() || number < 0.0) return null
        if (!id.contains(':') || id.startsWith(":") || id.endsWith(":")) return null
        return StrengthRule(tag, id, number)
    }

    /**
     * Точное совпадение типа важнее тега. Среди тегов берётся наибольшая сила.
     */
    fun resolveStrength(
        typeId: String,
        tagIds: Set<String>,
        rules: List<StrengthRule>,
        defaultStrength: Double,
    ): Double {
        for (rule in rules) {
            if (!rule.tag && rule.id == typeId) return rule.strength
        }
        var best: Double? = null
        for (rule in rules) {
            if (rule.tag && rule.id in tagIds) {
                val current = best
                best = if (current == null || rule.strength > current) rule.strength else current
            }
        }
        return best ?: defaultStrength
    }

    /**
     * [potionMultiplier] 0.5: Сила I даёт ×1.5, Замедление I делит на 1.5.
     * Уровень зелья — это amplifier + 1.
     */
    fun potionScale(strengthAmplifier: Int?, slownessAmplifier: Int?, potionMultiplier: Double): Double {
        val step = potionMultiplier.coerceAtLeast(0.0)
        var scale = 1.0
        if (strengthAmplifier != null && strengthAmplifier >= 0) {
            scale *= 1.0 + (strengthAmplifier + 1) * step
        }
        if (slownessAmplifier != null && slownessAmplifier >= 0) {
            val denom = 1.0 + (slownessAmplifier + 1) * step
            if (denom > 0.0) scale /= denom
        }
        return scale.coerceIn(0.0, 64.0)
    }

    fun environmentScale(inWater: Boolean, waterMultiplier: Double): Double {
        return if (inWater) waterMultiplier.coerceAtLeast(0.0) else 1.0
    }

    fun relativeMotion(
        displacementX: Double,
        displacementY: Double,
        displacementZ: Double,
        bodyX: Double,
        bodyY: Double,
        bodyZ: Double,
    ): Vec = Vec(
        displacementX - bodyX,
        displacementY - bodyY,
        displacementZ - bodyZ,
    )

    /**
     * How many blocks per tick the contraption may gain from this step.
     * A standing mob and a position jump add nothing. Walking reaches the cap.
     */
    /**
     * Speed added toward the mob when the lead is tight.
     * Slack and a zero strength add nothing. The result stays a fraction of a block per tick.
     */
    fun tensionDeltaV(distance: Double, strength: Double): Double? {
        if (!distance.isFinite() || !strength.isFinite() || strength <= 0.0) return null
        if (distance <= LEASH_SLACK) return null
        val span = (LEASH_FULL - LEASH_SLACK).coerceAtLeast(0.5)
        val pull = ((distance - LEASH_SLACK) / span).coerceIn(0.0, 1.0)
        val scale = (strength / PULL_REFERENCE).coerceIn(0.25, 4.0)
        val delta = TENSION_DELTA * pull * scale
        return if (delta.isFinite() && delta > 0.0) delta else null
    }

    /**
     * Доля веса конструкции, которую снимает натянутый поводок вверх.
     * Сила [PULL_REFERENCE] на полном натяжении и строго вверх снимает вес целиком.
     * Более сильный моб вес второй раз не отменяет: набор высоты остаётся в [tensionDeltaV].
     * [upward] — доля направления поводка, которая смотрит вверх, от 0 до 1.
     */
    fun liftSupport(deltaV: Double, upward: Double): Double {
        if (!deltaV.isFinite() || deltaV <= 0.0) return 0.0
        if (!upward.isFinite() || upward <= 0.0) return 0.0
        val share = upward.coerceIn(0.0, 1.0)
        val taut = (deltaV / TENSION_DELTA).coerceIn(0.0, 1.0)
        return share * taut
    }

    /** Множитель тяги из конфига. Ноль и мусор выключают толчок, потолок — [PULL_SCALE_MAX]. */
    fun pullScale(multiplier: Double): Double {
        if (!multiplier.isFinite() || multiplier <= 0.0) return 0.0
        return multiplier.coerceIn(0.0, PULL_SCALE_MAX)
    }

    fun pullDeltaV(speed: Double, strength: Double): Double? {
        if (!speed.isFinite() || !strength.isFinite() || strength <= 0.0) return null
        if (speed < PULL_MIN_SPEED || speed > PULL_MAX_SPEED) return null
        val effort = (speed / PULL_WALK).coerceIn(0.0, 1.0)
        val delta = PULL_DELTA_V * (strength / PULL_REFERENCE) * effort
        return if (delta.isFinite() && delta > 0.0) delta else null
    }

    /**
     * Направление берётся из движения. Длина импульса равна [strength]:
     * это и есть потолок за один серверный тик. Стоящий моб не тянет.
     */
    fun cappedImpulse(x: Double, y: Double, z: Double, strength: Double): Vec? {
        if (strength <= 0.0 || !strength.isFinite()) return null
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
        val speed = speed(x, y, z)
        if (speed < MIN_SPEED) return null
        val scale = strength / speed
        return Vec(x * scale, y * scale, z * scale)
    }

    fun <T : Comparable<T>> selectFirst(ids: List<T>, maxCount: Int): Set<T> {
        if (maxCount <= 0) return emptySet()
        return ids.distinct().sorted().take(maxCount).toSet()
    }

    /**
     * [interval] 0 выключает усталость. Пока идёт отдых, силы нет.
     * Тик, на котором счётчик доходит до интервала, уже не тянет: начинается отдых.
     */
    fun tickFatigue(
        workTicks: Int,
        restTicks: Int,
        selectedAndMoving: Boolean,
        interval: Int,
        restDuration: Int,
    ): FatigueTick {
        if (interval <= 0) {
            return FatigueTick(0, 0, applyForce = selectedAndMoving, restStarted = false)
        }
        if (restTicks > 0) {
            return FatigueTick(0, restTicks - 1, applyForce = false, restStarted = false)
        }
        if (!selectedAndMoving) {
            return FatigueTick(workTicks.coerceAtLeast(0), 0, applyForce = false, restStarted = false)
        }
        val next = workTicks.coerceAtLeast(0) + 1
        if (next >= interval) {
            return FatigueTick(0, restDuration.coerceAtLeast(1), applyForce = false, restStarted = true)
        }
        return FatigueTick(next, 0, applyForce = true, restStarted = false)
    }

    /** Горизонтальное направление круиза: сперва ход, иначе взгляд, иначе юг. */
    fun cruiseDirection(motionX: Double, motionZ: Double, lookX: Double, lookZ: Double): Pair<Double, Double> {
        return unitHorizontal(motionX, motionZ, CRUISE_MOTION)
            ?: unitHorizontal(lookX, lookZ, MIN_SPEED)
            ?: (0.0 to 1.0)
    }

    private fun unitHorizontal(x: Double, z: Double, minimum: Double): Pair<Double, Double>? {
        if (!x.isFinite() || !z.isFinite()) return null
        val length = hypot(x, z)
        if (length < minimum) return null
        return x / length to z / length
    }
}
