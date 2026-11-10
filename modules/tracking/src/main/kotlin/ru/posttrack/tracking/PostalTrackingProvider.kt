package ru.posttrack.tracking

import ru.posttrack.shipment.TrackingNumber

fun interface PostalTrackingProvider {
    fun findHistory(trackingNumber: TrackingNumber): List<PostalTrackingEvent>
}
