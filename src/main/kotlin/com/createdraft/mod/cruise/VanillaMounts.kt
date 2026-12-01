package com.createdraft.mod.cruise

import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.animal.horse.AbstractHorse

/** Верховые ванильные маунты 1.21.1. Круиз после спешивания только для них. */
object VanillaMounts {
    private val IDS = setOf(
        "minecraft:horse",
        "minecraft:donkey",
        "minecraft:mule",
        "minecraft:camel",
        "minecraft:skeleton_horse",
        "minecraft:zombie_horse",
        "minecraft:pig",
        "minecraft:strider",
    )

    fun isVanillaMount(entity: Entity): Boolean {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.type).toString() in IDS
    }

    /** An untamed horse can be sat on for a moment, and cruise must not stick to it. */
    fun canSteer(entity: Entity): Boolean {
        if (!isVanillaMount(entity)) return false
        val horse = entity as? AbstractHorse ?: return true
        return horse.isTamed
    }
}
