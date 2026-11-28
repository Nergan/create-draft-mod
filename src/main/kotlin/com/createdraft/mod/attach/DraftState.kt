package com.createdraft.mod.attach

import net.minecraft.nbt.CompoundTag

/** Серверное состояние упряжи. На клиент не синхронизируется. */
class DraftState {
    var workTicks: Int = 0
    var restTicks: Int = 0
    var cruise: Boolean = false
    var cruiseX: Double = 0.0
    var cruiseZ: Double = 1.0

    fun save(): CompoundTag {
        val tag = CompoundTag()
        tag.putInt("work", workTicks)
        tag.putInt("rest", restTicks)
        tag.putBoolean("cruise", cruise)
        tag.putDouble("cx", cruiseX)
        tag.putDouble("cz", cruiseZ)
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
            return state
        }
    }
}
