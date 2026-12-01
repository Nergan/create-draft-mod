package com.createdraft.mod.shaft

import com.createdraft.mod.CreateDraftMod
import com.createdraft.mod.logic.ShaftDrive
import net.minecraft.world.level.block.entity.BlockEntity
import net.neoforged.fml.ModList

/**
 * Вал Create обнуляет скорость, если сам её не вырабатывает. Миксин сообщает
 * обороты моба, а этот класс записывает их в кинетическую сеть.
 */
object CreateKinetics {
    fun loaded(): Boolean = ModList.get().isLoaded("create")

    /**
     * Снимает блок с сети. Пакет уходит только если блок остаётся в мире:
     * пакет после слома заставляет клиент Create снова нарисовать шестерню.
     */
    fun stop(blockEntity: BlockEntity, send: Boolean) {
        if (!loaded()) return
        try {
            call(blockEntity, "setSpeed", arrayOf(Float::class.javaPrimitiveType!!), 0f)
            call(blockEntity, "detachKinetics", emptyArray())
            if (send) call(blockEntity, "sendData", emptyArray())
        } catch (error: ReflectiveOperationException) {
            CreateDraftMod.LOGGER.debug("Create shaft release skipped: {}", error.toString())
        }
    }

    fun push(blockEntity: BlockEntity, rpm: Float, send: Boolean) {
        if (!loaded()) return
        try {
            call(blockEntity, "setSpeed", arrayOf(Float::class.javaPrimitiveType!!), rpm)
            if (rpm == 0f) {
                call(blockEntity, "detachKinetics", emptyArray())
                if (send) call(blockEntity, "sendData", emptyArray())
                return
            }
            val hasNetwork = call(blockEntity, "hasNetwork", emptyArray()) as? Boolean ?: false
            if (!hasNetwork) {
                call(
                    blockEntity,
                    "setNetwork",
                    arrayOf(java.lang.Long::class.java),
                    java.lang.Long.valueOf(blockEntity.blockPos.asLong()),
                )
                call(blockEntity, "attachKinetics", emptyArray())
            }
            val network = call(blockEntity, "getOrCreateNetwork", emptyArray()) ?: return
            call(
                network,
                "updateCapacityFor",
                arrayOf(kineticType(blockEntity.javaClass), Float::class.javaPrimitiveType!!),
                blockEntity,
                ShaftDrive.STRESS_CAPACITY,
            )
            call(network, "updateStress", emptyArray())
            if (send) call(blockEntity, "sendData", emptyArray())
        } catch (error: ReflectiveOperationException) {
            CreateDraftMod.LOGGER.debug("Create shaft drive skipped: {}", error.toString())
        }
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

    private fun kineticType(type: Class<*>): Class<*> {
        var current: Class<*>? = type
        while (current != null) {
            if (current.name == "com.simibubi.create.content.kinetics.base.KineticBlockEntity") return current
            current = current.superclass
        }
        return type
    }
}
