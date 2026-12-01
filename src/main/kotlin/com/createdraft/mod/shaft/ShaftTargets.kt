package com.createdraft.mod.shaft

import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.Level
import java.util.concurrent.ConcurrentHashMap

/**
 * Обороты, которые узел поводка просит у вала. Миксин Create читает эту карту,
 * чтобы вал считался источником вращения и не сбрасывал скорость.
 */
object ShaftTargets {
    private val speeds = ConcurrentHashMap<String, Float>()
    private val applied = ConcurrentHashMap<String, Float>()
    private val crews = ConcurrentHashMap<String, Int>()

    fun key(level: Level, pos: BlockPos): String {
        val dimension = level.dimension().location()
        return "$dimension ${pos.asLong()}"
    }

    fun set(level: Level, pos: BlockPos, rpm: Double, crew: Int = 1) {
        val id = key(level, pos)
        if (rpm == 0.0) {
            speeds.remove(id)
            applied.remove(id)
            crews.remove(id)
        } else {
            speeds[id] = rpm.toFloat()
            applied[id] = rpm.toFloat()
            crews[id] = crew.coerceAtLeast(1)
        }
    }

    fun applied(level: Level, pos: BlockPos): Float? = applied[key(level, pos)]

    fun clear(level: Level, pos: BlockPos) {
        val id = key(level, pos)
        speeds.remove(id)
        applied.remove(id)
        crews.remove(id)
    }

    fun rpm(dimension: ResourceLocation, pos: BlockPos): Float? = speeds["$dimension ${pos.asLong()}"]

    /** How many mobs are turning this block. Each one adds stress capacity. */
    fun crew(dimension: ResourceLocation, pos: BlockPos): Int = crews["$dimension ${pos.asLong()}"] ?: 1

    fun isDriveBlock(namespace: String, path: String): Boolean {
        return namespace == "create" && path in ShaftDrive.BLOCKS
    }
}
