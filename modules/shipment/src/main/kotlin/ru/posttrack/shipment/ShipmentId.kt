package ru.posttrack.shipment

import java.util.UUID

@JvmInline
value class ShipmentId(
    val value: UUID,
) {
    companion object {
        fun random(): ShipmentId = ShipmentId(UUID.randomUUID())
    }
}
