package com.createdraft.mod.config

import com.createdraft.mod.CreateDraftMod
import com.createdraft.mod.logic.DraftForce
import net.neoforged.neoforge.common.ModConfigSpec

/**
 * Серверный конфиг. Файл: `config/createdraft-server.toml`.
 * Числа силы — потолок импульса за один серверный тик. В игре не калибровались.
 */
class DraftServerConfig(builder: ModConfigSpec.Builder) {
    val enabled: ModConfigSpec.BooleanValue
    val defaultStrength: ModConfigSpec.DoubleValue
    val strength: ModConfigSpec.ConfigValue<*>
    val potionMultiplier: ModConfigSpec.DoubleValue
    val waterMultiplier: ModConfigSpec.DoubleValue
    val maxMobs: ModConfigSpec.IntValue
    val fatigueIntervalTicks: ModConfigSpec.IntValue
    val restDurationTicks: ModConfigSpec.IntValue
    val shaftSpeed: ModConfigSpec.DoubleValue
    val pullMultiplier: ModConfigSpec.DoubleValue

    init {
        builder.push("draft")
        enabled = builder
            .comment("Выключатель. false — мобы не толкают конструкции.")
            .translation("createdraft.configuration.draft.enabled")
            .define("enabled", true)
        defaultStrength = builder
            .comment(
                "Сила моба, если его тип и теги не перечислены в strength.",
                "Это потолок длины импульса за серверный тик. 0 отключает таких мобов.",
            )
            .translation("createdraft.configuration.draft.default_strength")
            .defineInRange("default_strength", 40.0, 0.0, 100000.0)
        strength = builder
            .comment(
                "Сила по типу или тегу. Строка `namespace:path=число` — тип сущности.",
                "Строка `#namespace:path=число` — тег типов сущностей. Тип важнее тега.",
                "Если подошли несколько тегов, берётся большая сила. Строка с // игнорируется.",
                "Пример тега: `#minecraft:raiders=30`.",
            )
            .translation("createdraft.configuration.draft.strength")
            .defineList<String>(
                "strength",
                { ArrayList(DraftForce.DEFAULT_STRENGTH_LINES) },
                { "" },
                { entry -> entry is String },
            )
        potionMultiplier = builder
            .comment(
                "Шаг зелий. 0.5: Сила I умножает тягу на 1.5, Сила II на 2.",
                "Замедление I делит тягу на 1.5. 0 выключает учёт зелий.",
            )
            .translation("createdraft.configuration.draft.potion_multiplier")
            .defineInRange("potion_multiplier", 0.5, 0.0, 10.0)
        waterMultiplier = builder
            .comment("Множитель, пока моб в воде. 1 — как на суше, 0 — в воде не тянет.")
            .translation("createdraft.configuration.draft.water_multiplier")
            .defineInRange("water_multiplier", 0.6, 0.0, 10.0)
        maxMobs = builder
            .comment(
                "Сколько мобов одной конструкции за тик добавляют силу.",
                "Берутся первые по UUID. Остальные поводок держат, но не толкают и не копят усталость.",
            )
            .translation("createdraft.configuration.draft.max_mobs")
            .defineInRange("max_mobs", 4, 0, 64)
        fatigueIntervalTicks = builder
            .comment(
                "Сколько серверных тиков моб тянет, прежде чем устать. 20 тиков — секунда.",
                "0 выключает усталость. Тик, на котором интервал кончился, уже без силы.",
            )
            .translation("createdraft.configuration.draft.fatigue_interval_ticks")
            .defineInRange("fatigue_interval_ticks", 1200, 0, 72000)
        restDurationTicks = builder
            .comment(
                "Сколько тиков моб отдыхает: сила не добавляется, на моба вешается Замедление I.",
                "Приручённый фантом tamedphantoms дополнительно садится, если метод доступен.",
            )
            .translation("createdraft.configuration.draft.rest_duration_ticks")
            .defineInRange("rest_duration_ticks", 200, 1, 72000)
        shaftSpeed = builder
            .comment(
                "Множитель оборотов, которые моб отдаёт валу или шестерне.",
                "1 — как прошёл шаг. 2 — вдвое быстрее при том же шаге. 0 — блок не крутится.",
                "Несколько мобов на одном блоке складывают шаги, и этот множитель применяется к сумме.",
            )
            .translation("createdraft.configuration.draft.shaft_speed")
            .defineInRange("shaft_speed", 1.0, 0.0, 4.0)
        pullMultiplier = builder
            .comment(
                "Множитель тяги поводка. 1 — как в формуле. 2 — вдвое сильнее и летающий моб держит вдвое больший вес.",
                "Тяжёлая конструкция аэронавтики почти не едет и не поднимается, пока это число не вырастет.",
                "0 выключает толчок. Выше 16 не берётся.",
            )
            .translation("createdraft.configuration.draft.pull_multiplier")
            .defineInRange("pull_multiplier", 1.0, 0.0, 16.0)
        builder.pop()
    }

    companion object {
        val SPEC: ModConfigSpec
        val CONFIG: DraftServerConfig

        init {
            val pair = ModConfigSpec.Builder().configure(::DraftServerConfig)
            CONFIG = pair.getLeft()
            SPEC = pair.getRight()
        }

        private var cachedKey: String = ""
        private var cachedRules: List<DraftForce.StrengthRule> = emptyList()

        fun snapshot(): DraftSettings {
            if (!SPEC.isLoaded) return DraftSettings.DISABLED
            val cfg = CONFIG
            return DraftSettings(
                enabled = cfg.enabled.get(),
                defaultStrength = cfg.defaultStrength.get(),
                rules = rules(),
                potionMultiplier = cfg.potionMultiplier.get(),
                waterMultiplier = cfg.waterMultiplier.get(),
                maxMobs = cfg.maxMobs.get(),
                fatigueIntervalTicks = cfg.fatigueIntervalTicks.get(),
                restDurationTicks = cfg.restDurationTicks.get(),
                shaftSpeed = cfg.shaftSpeed.get(),
                pullMultiplier = cfg.pullMultiplier.get(),
            )
        }

        private fun rules(): List<DraftForce.StrengthRule> {
            val raw = (CONFIG.strength.get() as List<*>).map { it.toString() }
            val key = raw.joinToString("\n")
            if (key == cachedKey) return cachedRules
            val parsed = DraftForce.parseRules(raw)
            if (parsed.skipped > 0) {
                CreateDraftMod.LOGGER.warn("createdraft: skipped {} unreadable strength line(s)", parsed.skipped)
            }
            cachedKey = key
            cachedRules = parsed.rules
            return cachedRules
        }
    }
}

data class DraftSettings(
    val enabled: Boolean,
    val defaultStrength: Double,
    val rules: List<DraftForce.StrengthRule>,
    val potionMultiplier: Double,
    val waterMultiplier: Double,
    val maxMobs: Int,
    val fatigueIntervalTicks: Int,
    val restDurationTicks: Int,
    val shaftSpeed: Double,
    val pullMultiplier: Double,
) {
    companion object {
        val DISABLED = DraftSettings(
            enabled = false,
            defaultStrength = 0.0,
            rules = emptyList(),
            potionMultiplier = 0.0,
            waterMultiplier = 1.0,
            maxMobs = 0,
            fatigueIntervalTicks = 0,
            restDurationTicks = 1,
            shaftSpeed = 1.0,
            pullMultiplier = 1.0,
        )
    }
}
