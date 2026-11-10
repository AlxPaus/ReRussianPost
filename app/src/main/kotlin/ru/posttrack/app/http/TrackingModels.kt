package ru.posttrack.app.http

import kotlinx.serialization.Serializable
import ru.posttrack.tracking.PostalTrackingEvent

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
