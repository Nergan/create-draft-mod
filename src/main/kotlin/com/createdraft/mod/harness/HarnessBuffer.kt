package com.createdraft.mod.harness

import java.util.UUID

/** Последний замер по каждому мобу. Пока физика не забрала замер, новый тик его заменяет. */
object HarnessBuffer {
    private val latest = LinkedHashMap<UUID, HarnessSample>()

    fun put(sample: HarnessSample) {
        latest[sample.uuid] = sample
    }

    fun drain(): List<HarnessSample> {
        if (latest.isEmpty()) return emptyList()
        val copy = ArrayList(latest.values)
        latest.clear()
        return copy
    }
}
