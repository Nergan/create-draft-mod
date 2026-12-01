package com.createdraft.mod.harness

import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sign

/**
 * Водяное колесо и колесо Aeronautics на едущей конструкции крутятся от скорости
 * корпуса, а не стоят, пока их не толкает вода или кинетическая сеть.
 */
object RollingWheels {
    private const val STEP = 4f
    private const val CAP = 240f
    private val lastRpm = HashMap<Long, Float>()

    /** Обороты для getGeneratedSpeed. Ноль значит «оставить расчёт Create». */
    fun rpm(blockEntity: BlockEntity): Float {
        val level = blockEntity.level ?: return 0f
        if (level.isClientSide) return 0f
        val velocity = SableImpulse.localShipVelocity(level, blockEntity.blockPos)
        val key = key(level.dimension().location().hashCode(), blockEntity.blockPos)
        if (velocity.lengthSqr() < 1.0e-8) {
            lastRpm.remove(key)
            return 0f
        }
        val state = blockEntity.blockState
        val radius = if (BuiltInRegistries.BLOCK.getKey(state.block).path == "large_water_wheel") 1.5 else 1.125
        val radians = ShaftDrive.rollRadians(axisOf(blockEntity), velocity.x, velocity.y, velocity.z, radius)
        val raw = (radians * 600.0 / PI).toFloat()
        if (!raw.isFinite()) return 0f
        var stepped = (round(raw / STEP) * STEP).coerceIn(-CAP, CAP)
        if (abs(stepped) < STEP) stepped = 0f
        val previous = lastRpm[key]
        if (previous != null && previous != 0f && stepped != 0f && sign(previous) != sign(stepped)) {
            lastRpm[key] = 0f
            return 0f
        }
        if (previous != null && abs(previous - stepped) < STEP && sign(previous) == sign(stepped)) return previous
        if (stepped == 0f) lastRpm.remove(key) else lastRpm[key] = stepped
        if (lastRpm.size > 4096) lastRpm.clear()
        return stepped
    }

    /**
     * Радианы за клиентский тик для колеса Aeronautics, если его собственный
     * расчёт скорости ничего не добавил.
     */
    fun mountRadians(blockEntity: BlockEntity): Double {
        val level = blockEntity.level ?: return 0.0
        if (!level.isClientSide) return 0.0
        val delta = SableImpulse.clientLocalDelta(blockEntity) ?: return 0.0
        return ShaftDrive.rollRadians(axisOf(blockEntity), delta.x, delta.y, delta.z, tireRadius(blockEntity))
    }

    private fun axisOf(blockEntity: BlockEntity): Int {
        val state = blockEntity.blockState
        val axis = when {
            state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ->
                state.getValue(BlockStateProperties.HORIZONTAL_FACING).axis
            state.hasProperty(BlockStateProperties.FACING) ->
                state.getValue(BlockStateProperties.FACING).axis
            state.hasProperty(BlockStateProperties.AXIS) ->
                state.getValue(BlockStateProperties.AXIS)
            else -> Direction.Axis.Y
        }
        return axis.ordinal
    }

    private fun tireRadius(blockEntity: BlockEntity): Double {
        if (tireBroken) return 0.75
        return try {
            val stack = blockEntity.javaClass.getMethod("getHeldItem").invoke(blockEntity) as? ItemStack
            if (stack == null || stack.isEmpty) return 0.75
            val type = Class.forName("dev.ryanhcode.offroad.index.OffroadDataComponents").getField("TIRE").get(null)
            val getter = stack.javaClass.methods.firstOrNull { method ->
                method.name == "get" && method.parameterCount == 1 && method.parameterTypes[0].isInstance(type)
            } ?: return 0.75
            val tire = getter.invoke(stack, type) ?: return 0.75
            val radius = tire.javaClass.getMethod("radius").invoke(tire) as? Float ?: return 0.75
            if (!radius.isFinite() || radius < 0.05f) 0.75 else radius.toDouble()
        } catch (_: Throwable) {
            tireBroken = true
            0.75
        }
    }

    private fun key(dimension: Int, pos: BlockPos): Long {
        return (dimension.toLong() shl 48) xor (pos.asLong() and 0x0000ffffffffffffL)
    }

    private var tireBroken = false
}
