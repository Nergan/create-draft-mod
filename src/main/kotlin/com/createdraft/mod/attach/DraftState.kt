package com.createdraft.mod.attach

import net.minecraft.nbt.CompoundTag

/** Серверное состояние упряжи. На клиент не синхронизируется. */
class DraftState {
    var workTicks: Int = 0
    var restTicks: Int = 0
    var cruise: Boolean = false
    var cruiseX: Double = 0.0
    var cruiseZ: Double = 1.0
    /** +1 turns the shaft the positive way. -1 reverses it. */
    var orbitSign: Int = 1

    fun save(): CompoundTag {
        val tag = CompoundTag()
        tag.putInt("work", workTicks)
        tag.putInt("rest", restTicks)
        tag.putBoolean("cruise", cruise)
        tag.putDouble("cx", cruiseX)
        tag.putDouble("cz", cruiseZ)
        tag.putInt("orbit", if (orbitSign < 0) -1 else 1)
        return tag
    }

    companion object {
        fun load(tag: CompoundTag): DraftState {
            val state = DraftState()
            state.workTicks = tag.getInt("work")
            state.restTicks = tag.getInt("rest")
            state.cruise = tag.getBoolean("cruise")
            state.cruiseX = tag.getDouble("cx")
            state.cruiseZ = tag.getDouble("cz")
            state.orbitSign = if (tag.getInt("orbit") < 0) -1 else 1
            return state
        }
    }
}
