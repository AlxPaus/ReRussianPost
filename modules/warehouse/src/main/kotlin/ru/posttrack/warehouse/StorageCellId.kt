package ru.posttrack.warehouse

import java.util.UUID

@JvmInline
value class StorageCellId(
    val value: UUID,
) {
    companion object {
        fun random(): StorageCellId = StorageCellId(UUID.randomUUID())
    }
}
