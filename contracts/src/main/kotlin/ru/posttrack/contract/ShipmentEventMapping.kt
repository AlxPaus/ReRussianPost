package ru.posttrack.contract

import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.ShipmentStatus
import ru.posttrack.tracking.TrackingEvent
import ru.posttrack.tracking.TrackingEventId
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

const val SHIPMENT_EVENTS_TOPIC = "posttrack.shipment-events.v1"

fun TrackingEvent.toMessage(): ShipmentEvent =
    ShipmentEvent
        .newBuilder()
        .setId(id.value.toString())
        .setShipmentId(shipmentId.value.toString())
        .setStatus(status.name)
        .setLocation(location)
        .setOccurredAt(occurredAt.toString())
        .apply { this@toMessage.expectedDeliveryDate?.let { setExpectedDeliveryDate(it.toString()) } }
        .build()

fun ShipmentEvent.toDomain(): TrackingEvent =
    TrackingEvent.restore(
        TrackingEventId(UUID.fromString(id)),
        ShipmentId(UUID.fromString(shipmentId)),
        ShipmentStatus.valueOf(status),
        location,
        if (hasExpectedDeliveryDate()) LocalDate.parse(expectedDeliveryDate) else null,
        Instant.parse(occurredAt),
    )
