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
    private val spunAt = HashMap<Long, Long>()
    private val mountSpin = HashMap<Long, Double>()
    private var speedField: java.lang.reflect.Field? = null
    private var angleField: java.lang.reflect.Field? = null
    private var lastAngleField: java.lang.reflect.Field? = null
    private var speedBroken = false
    private var angleBroken = false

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
     * Обороты, которые клиент показывает на водяном колесе.
     * null — корабль не сдвинул это колесо, и скорость Create трогать не надо.
     */
    fun visualRpm(blockEntity: BlockEntity): Float? {
        val level = blockEntity.level ?: return null
        if (!level.isClientSide) return null
        val path = BuiltInRegistries.BLOCK.getKey(blockEntity.blockState.block).path
        if (path != "water_wheel" && path != "large_water_wheel") return null
        val delta = SableImpulse.clientLocalDelta(blockEntity) ?: return null
        if (delta.lengthSqr() < 1.0e-8) return null
        val radius = if (path == "large_water_wheel") 1.5 else 1.125
        val radians = ShaftDrive.rollRadians(axisOf(blockEntity), delta.x, delta.y, delta.z, radius)
        val raw = (radians * 600.0 / PI).toFloat()
        if (!raw.isFinite() || abs(raw) < 0.5f) return null
        return raw.coerceIn(-CAP, CAP)
    }

    /** Пишет обороты в поле, которое читает отрисовка Create. Сеть от этого не трогается. */
    fun show(blockEntity: BlockEntity, rpm: Float) {
        if (speedBroken || !rpm.isFinite()) return
        try {
            val field = speedField ?: findSpeed(blockEntity.javaClass) ?: return
            field.setFloat(blockEntity, rpm)
        } catch (_: Throwable) {
            speedBroken = true
        }
    }

    /**
     * Крутит колесо Aeronautics от сдвига позы.
     * За тик угол копится один раз, а записывается и из tick, и из отрисовки:
     * собственный код колеса каждый тик обнуляет угол, если скорости тела нет.
     */
    fun rollMount(blockEntity: BlockEntity) {
        if (angleBroken) return
        val level = blockEntity.level ?: return
        if (!level.isClientSide) return
        val key = key(level.dimension().location().hashCode(), blockEntity.blockPos)
        if (spunAt[key] != level.gameTime) {
            val delta = SableImpulse.clientLocalDelta(blockEntity) ?: return
            spunAt[key] = level.gameTime
            if (spunAt.size > 4096) spunAt.clear()
            if (delta.lengthSqr() >= 1.0e-8) {
                val extra = ShaftDrive.rollRadians(
                    axisOf(blockEntity),
                    delta.x,
                    delta.y,
                    delta.z,
                    tireRadius(blockEntity),
                )
                if (extra.isFinite() && extra != 0.0) {
                    val previous = mountSpin[key] ?: readAngle(blockEntity)
                    mountSpin[key] = previous + extra
                    if (mountSpin.size > 4096) mountSpin.clear()
                }
            }
        }
        val want = mountSpin[key] ?: return
        writeAngle(blockEntity, want)
    }

    private fun readAngle(blockEntity: BlockEntity): Double {
        val field = angleFields(blockEntity) ?: return 0.0
        return try {
            field.getDouble(blockEntity)
        } catch (_: Throwable) {
            angleBroken = true
            0.0
        }
    }

    private fun writeAngle(blockEntity: BlockEntity, angle: Double) {
        val current = angleFields(blockEntity) ?: return
        val last = lastAngleField ?: return
        try {
            last.setDouble(blockEntity, current.getDouble(blockEntity))
            current.setDouble(blockEntity, angle)
        } catch (_: Throwable) {
            angleBroken = true
        }
    }

    private fun angleFields(blockEntity: BlockEntity): java.lang.reflect.Field? {
        if (angleField != null) return angleField
        var type: Class<*>? = blockEntity.javaClass
        while (type != null && type != Any::class.java) {
            val found = type.declaredFields.firstOrNull { field ->
                field.name == "angle" && field.type == java.lang.Double.TYPE
            }
            val previous = type.declaredFields.firstOrNull { field ->
                field.name == "lastAngle" && field.type == java.lang.Double.TYPE
            }
            if (found != null && previous != null) {
                found.isAccessible = true
                previous.isAccessible = true
                angleField = found
                lastAngleField = previous
                return found
            }
            type = type.superclass
        }
        angleBroken = true
        return null
    }

    private fun findSpeed(type: Class<*>): java.lang.reflect.Field? {
        var current: Class<*>? = type
        while (current != null && current != Any::class.java) {
            val found = current.declaredFields.firstOrNull { field ->
                field.name == "speed" && field.type == java.lang.Float.TYPE
            }
            if (found != null) {
                found.isAccessible = true
                speedField = found
                return found
            }
            current = current.superclass
        }
        speedBroken = true
        return null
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
