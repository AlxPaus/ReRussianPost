package ru.posttrack.tracking

import ru.posttrack.shipment.TrackingNumber
import java.time.Instant

data class PostalTrackingEvent(
    val trackingNumber: TrackingNumber,
    val operationType: Int,
    val operationAttribute: Int,
    val status: String,
    val location: String,
    val occurredAt: Instant,
) {
    init {
        require(status.isNotBlank())
        require(status.length <= 255)
        require(location.isNotBlank())
        require(location.length <= 255)
    }
}
