package ru.posttrack.tracking

import ru.posttrack.shipment.TrackingNumber

interface PostalTrackingEventRepository {
    fun findByTrackingNumber(trackingNumber: TrackingNumber): List<PostalTrackingEvent>

    fun saveAll(events: List<PostalTrackingEvent>)
}
