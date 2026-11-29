package com.createdraft.mod.shaft

import com.createdraft.mod.CreateDraftMod
import net.minecraft.core.registries.Registries
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.MobCategory
import net.neoforged.neoforge.registries.DeferredRegister
import java.util.function.Supplier

object ModContent {
    val ENTITIES: DeferredRegister<EntityType<*>> =
        DeferredRegister.create(Registries.ENTITY_TYPE, CreateDraftMod.MOD_ID)

    val SHAFT_HITCH: Supplier<EntityType<ShaftHitchEntity>> = ENTITIES.register("shaft_hitch") { ->
        EntityType.Builder.of(::ShaftHitchEntity, MobCategory.MISC)
            .sized(0.5f, 0.5f)
            .clientTrackingRange(10)
            .updateInterval(10)
            .build("shaft_hitch")
    }
}
