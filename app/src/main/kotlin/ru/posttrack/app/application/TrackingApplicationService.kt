package ru.posttrack.app.application

import ru.posttrack.identity.UserRole
import ru.posttrack.shared.PhoneNumber
import ru.posttrack.shared.TransactionManager
import ru.posttrack.identity.UserId
import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentRepository
import ru.posttrack.shipment.TrackingNumber
import ru.posttrack.tracking.PostalTrackingEvent
import ru.posttrack.tracking.PostalTrackingEventRepository
import ru.posttrack.tracking.PostalTrackingProvider

class TrackingApplicationService(
    private val shipments: ShipmentRepository,
    private val postalEvents: PostalTrackingEventRepository,
    private val postalTracking: PostalTrackingProvider,
    private val transactions: TransactionManager,
    private val access: AccessPolicy,
) {
    fun findShipment(
        userId: UserId,
        trackingNumber: TrackingNumber,
    ): Shipment =
        transactions.execute {
            findAccessibleShipment(userId, trackingNumber)
        }

    fun findByRecipientPhone(
        userId: UserId,
        phone: PhoneNumber,
    ): List<Shipment> =
        transactions.execute {
            access.requireRole(userId, UserRole.OPERATOR)
            shipments.findByRecipientPhone(phone)
        }

    fun history(
        userId: UserId,
        trackingNumber: TrackingNumber,
    ): List<PostalTrackingEvent> {
        transactions.execute { findAccessibleShipment(userId, trackingNumber) }
        val currentEvents = postalTracking.findHistory(trackingNumber)
        transactions.execute { postalEvents.saveAll(currentEvents) }
        return transactions.execute { postalEvents.findByTrackingNumber(trackingNumber) }
    }

    private fun findAccessibleShipment(
        userId: UserId,
        trackingNumber: TrackingNumber,
    ): Shipment {
        val user = access.requireRole(userId, UserRole.CLIENT, UserRole.OPERATOR, UserRole.COURIER)
        val shipment = shipments.findByTrackingNumber(trackingNumber) ?: throw EntityNotFound("Shipment")
        access.requireShipmentAccess(user, shipment)
        return shipment
    }
}
