package ru.posttrack.tracking

import java.util.UUID

@JvmInline
value class TrackingEventId(
    val value: UUID,
) {
    companion object {
        fun random(): TrackingEventId = TrackingEventId(UUID.randomUUID())
    }
}
