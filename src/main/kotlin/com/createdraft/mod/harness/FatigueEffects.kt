package com.createdraft.mod.harness

import com.createdraft.mod.CreateDraftMod
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.LivingEntity
import net.neoforged.fml.ModList

/**
 * Отдых: короткое Замедление и, для приручённого фантома, посадка.
 * В [com.tamedphantoms.mod.api.TamedPhantomsApi] посадки нет.
 * Если класс фантома на месте, зовём публичный `setOrderedToSit(boolean, boolean)`.
 * Нет мода или метода — только перестаём давать силу, без падения сервера.
 */
object FatigueEffects {
    private const val PHANTOM_CLASS = "com.tamedphantoms.mod.entity.TamedPhantomEntity"
    private var phantomSitBroken = false

    fun beginRest(mob: LivingEntity, restTicks: Int) {
        val duration = restTicks.coerceAtLeast(1)
        mob.addEffect(MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 0, false, true, true))
        sitTamedPhantom(mob)
    }

    private fun sitTamedPhantom(mob: LivingEntity) {
        if (phantomSitBroken) return
        if (!ModList.get().isLoaded("tamedphantoms")) return
        try {
            val cls = Class.forName(PHANTOM_CLASS)
            if (!cls.isInstance(mob)) return
            val tamed = cls.getMethod("getTamed").invoke(mob) as? Boolean ?: return
            if (!tamed) return
            val bool = java.lang.Boolean.TYPE
            cls.getMethod("setOrderedToSit", bool, bool).invoke(mob, true, true)
        } catch (error: Throwable) {
            phantomSitBroken = true
            CreateDraftMod.LOGGER.warn(
                "tamedphantoms is present, but sit/land is not callable. Fatigue will only stop force.",
                error,
            )
        }
    }
}
