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

    fun key(level: Level, pos: BlockPos): String {
        val dimension = level.dimension().location()
        return "$dimension ${pos.asLong()}"
    }

    fun set(level: Level, pos: BlockPos, rpm: Double) {
        val id = key(level, pos)
        if (rpm == 0.0) speeds.remove(id) else speeds[id] = rpm.toFloat()
    }

    fun clear(level: Level, pos: BlockPos) {
        speeds.remove(key(level, pos))
    }

    fun rpm(dimension: ResourceLocation, pos: BlockPos): Float? = speeds["$dimension ${pos.asLong()}"]

    fun isDriveBlock(namespace: String, path: String): Boolean {
        return namespace == "create" && path in ShaftDrive.BLOCKS
    }
}
