package ru.posttrack.app.http

import kotlinx.serialization.Serializable
import ru.posttrack.tracking.PostalTrackingEvent
import ru.posttrack.tracking.TrackingEvent

@Serializable
data class TrackingEventResponse(
    val trackingNumber: String,
    val operationType: Int,
    val operationAttribute: Int,
    val status: String,
    val location: String,
    val occurredAt: String,
)

fun PostalTrackingEvent.toResponse(): TrackingEventResponse =
    TrackingEventResponse(
        trackingNumber.value,
        operationType,
        operationAttribute,
        status,
        location,
        occurredAt.toString(),
    )

@Serializable
data class ShipmentEventResponse(
    val id: String,
    val status: String,
    val location: String,
    val occurredAt: String,
    val expectedDeliveryDate: String?,
)

fun TrackingEvent.toResponse(): ShipmentEventResponse =
    ShipmentEventResponse(id.value.toString(), status.name, location, occurredAt.toString(), expectedDeliveryDate?.toString())
