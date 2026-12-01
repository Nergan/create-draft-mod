package com.createdraft.mod.shaft

import com.createdraft.mod.CreateDraftMod
import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.core.BlockPos
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BlockEntity
import net.neoforged.fml.ModList
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Вал Create обнуляет скорость, если сам её не вырабатывает. Миксин сообщает
 * обороты моба, а этот класс записывает их в кинетическую сеть.
 */
object CreateKinetics {
    fun loaded(): Boolean = ModList.get().isLoaded("create")

    /**
     * Сообщает валу обороты так же, как это делает генератор Create:
     * скорость записывается один раз и раздаётся сети через attachKinetics.
     * Повтор каждого тика не копится и не крутит соседей в старую сторону.
     * Пакет уходит только пока блок ещё стоит. Пакет по воздуху оставляет фантом.
     */
    /** True, пока этот поводок реально крутит блок. По этому же признаку выдаётся достижение. */
    fun sync(level: Level, pos: BlockPos, blockEntity: BlockEntity, rpm: Double, crew: Int = 1): Boolean {
        if (!loaded() || blockEntity.isRemoved) return false
        if (level.getBlockState(pos).isAir) return false
        val want = if (!rpm.isFinite() || abs(rpm) < 1.0) 0f else rpm.roundToInt().toFloat()
            .coerceIn(-ShaftDrive.TEAM_CAP.toFloat(), ShaftDrive.TEAM_CAP.toFloat())
        val previous = ShaftTargets.applied(level, pos)
        if (previous == want || (previous == null && want == 0f)) {
            if (want != 0f) refreshCrew(level, pos, blockEntity, want, crew)
            return want != 0f
        }
        if (want == 0f) {
            ShaftTargets.clear(level, pos)
            release(blockEntity)
            return false
        }
        // Мелкое дрожание не снимает блок с сети. Create ломает блок,
        // когда счётчик мерцания переходит 128 и когда знак скорости меняется.
        if (previous != null && abs(previous - want) < 4f) {
            refreshCrew(level, pos, blockEntity, previous, crew)
            return previous != 0f
        }
        if (previous != null && previous != 0f && sign(previous) != sign(want)) {
            ShaftTargets.clear(level, pos)
            release(blockEntity)
            return false
        }
        if (previous == null && foreignSource(blockEntity)) return false
        ShaftTargets.set(level, pos, want.toDouble(), crew.coerceAtLeast(1))
        try {
            if (previous == null || previous == 0f) start(blockEntity, want) else retarget(blockEntity, want)
            sendIfPresent(blockEntity)
        } catch (error: ReflectiveOperationException) {
            CreateDraftMod.LOGGER.debug("Create shaft drive skipped: {}", error.toString())
            return false
        }
        return true
    }

    /**
     * Два моба крутят блок в разные стороны. Create в таком случае ломает блок,
     * а не усредняет обороты до нуля.
     */
    fun collide(level: Level, pos: BlockPos) {
        ShaftTargets.clear(level, pos)
        if (level.getBlockState(pos).isAir) return
        level.destroyBlock(pos, true)
    }

    /** Снимает блок с сети, только если он ещё стоит. */
    fun release(blockEntity: BlockEntity) {
        if (!loaded() || blockEntity.isRemoved) return
        val level = blockEntity.level ?: return
        if (level.getBlockState(blockEntity.blockPos).isAir) return
        try {
            call(blockEntity, "setSpeed", arrayOf(Float::class.javaPrimitiveType!!), 0f)
            call(blockEntity, "detachKinetics", emptyArray())
            call(blockEntity, "setNetwork", arrayOf(java.lang.Long::class.java), null)
            sendIfPresent(blockEntity)
        } catch (error: ReflectiveOperationException) {
            CreateDraftMod.LOGGER.debug("Create shaft release skipped: {}", error.toString())
        }
    }

    private fun start(blockEntity: BlockEntity, rpm: Float) {
        call(blockEntity, "setSpeed", arrayOf(Float::class.javaPrimitiveType!!), rpm)
        call(blockEntity, "setSource", arrayOf(BlockPos::class.java), blockEntity.blockPos)
        call(
            blockEntity,
            "setNetwork",
            arrayOf(java.lang.Long::class.java),
            java.lang.Long.valueOf(blockEntity.blockPos.asLong()),
        )
        call(blockEntity, "attachKinetics", emptyArray())
        grantCapacity(blockEntity)
    }

    private fun retarget(blockEntity: BlockEntity, rpm: Float) {
        call(blockEntity, "detachKinetics", emptyArray())
        call(blockEntity, "setSpeed", arrayOf(Float::class.javaPrimitiveType!!), rpm)
        call(blockEntity, "setSource", arrayOf(BlockPos::class.java), blockEntity.blockPos)
        call(blockEntity, "attachKinetics", emptyArray())
        grantCapacity(blockEntity)
    }

    /** Число мобов меняет ёмкость, даже если обороты на этом тике те же. */
    private fun refreshCrew(level: Level, pos: BlockPos, blockEntity: BlockEntity, rpm: Float, crew: Int) {
        val next = crew.coerceAtLeast(1)
        if (ShaftTargets.crew(level.dimension().location(), pos) == next) return
        ShaftTargets.set(level, pos, rpm.toDouble(), next)
        grantCapacity(blockEntity)
    }

    /** The stored capacity is SU per rpm. The network multiplies it by the generated speed. */
    private fun grantCapacity(blockEntity: BlockEntity) {
        try {
            val network = call(blockEntity, "getOrCreateNetwork", emptyArray()) ?: return
            call(
                network,
                "updateCapacityFor",
                arrayOf(kineticClass(blockEntity), Float::class.javaPrimitiveType!!),
                blockEntity,
                ShaftDrive.STRESS_CAPACITY * crewOf(blockEntity),
            )
        } catch (error: ReflectiveOperationException) {
            CreateDraftMod.LOGGER.debug("Create capacity update skipped: {}", error.toString())
        }
    }

    private fun crewOf(blockEntity: BlockEntity): Int {
        val level = blockEntity.level ?: return 1
        return ShaftTargets.crew(level.dimension().location(), blockEntity.blockPos).coerceAtLeast(1)
    }

    private fun kineticClass(blockEntity: BlockEntity): Class<*> {
        var current: Class<*>? = blockEntity.javaClass
        while (current != null) {
            if (current.name == "com.simibubi.create.content.kinetics.base.KineticBlockEntity") return current
            current = current.superclass
        }
        return blockEntity.javaClass
    }

    private fun sendIfPresent(blockEntity: BlockEntity) {
        val level = blockEntity.level ?: return
        val state = level.getBlockState(blockEntity.blockPos)
        if (state.isAir || !state.hasBlockEntity()) return
        call(blockEntity, "sendData", emptyArray())
    }

    /** Чужая машина уже крутит этот блок. Моб её не перехватывает и не ломает. */
    private fun foreignSource(blockEntity: BlockEntity): Boolean {
        val source = sourcePos(blockEntity) ?: return false
        return source != blockEntity.blockPos
    }

    private fun sourcePos(blockEntity: BlockEntity): BlockPos? {
        var current: Class<*>? = blockEntity.javaClass
        while (current != null) {
            val field = current.declaredFields.firstOrNull { it.name == "source" && it.type == BlockPos::class.java }
            if (field != null) {
                field.isAccessible = true
                return field.get(blockEntity) as? BlockPos
            }
            current = current.superclass
        }
        return null
    }

    private fun call(target: Any, name: String, parameterTypes: Array<Class<*>>, vararg args: Any?): Any? {
        var current: Class<*>? = target.javaClass
        while (current != null) {
            val method = current.declaredMethods.firstOrNull { candidate ->
                candidate.name == name &&
                    candidate.parameterCount == parameterTypes.size &&
                    candidate.parameterTypes.indices.all { index ->
                        val found = candidate.parameterTypes[index]
                        val wanted = parameterTypes[index]
                        found == wanted || found.isAssignableFrom(wanted)
                    }
            }
            if (method != null) {
                method.isAccessible = true
                return method.invoke(target, *args)
            }
            current = current.superclass
        }
        return null
    }
}
