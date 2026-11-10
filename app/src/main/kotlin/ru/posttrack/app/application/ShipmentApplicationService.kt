package ru.posttrack.app.application

import ru.posttrack.identity.UserRole
import ru.posttrack.pricing.DeliveryQuoteRepository
import ru.posttrack.shared.TransactionManager
import ru.posttrack.identity.UserId
import ru.posttrack.pricing.QuoteId
import ru.posttrack.pricing.WeightGrams
import ru.posttrack.shipment.PostalAddress
import ru.posttrack.shipment.PostalShipmentOrder
import ru.posttrack.shipment.PostalShipmentProvider
import ru.posttrack.shipment.Recipient
import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.ShipmentRepository
import ru.posttrack.tracking.TrackingEvent
import ru.posttrack.tracking.TrackingEventId
import ru.posttrack.tracking.TrackingEventRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

data class CreateShipmentCommand(
    val quoteId: QuoteId,
    val recipient: Recipient,
    val from: PostalAddress,
    val to: PostalAddress,
)

class ShipmentApplicationService(
    private val shipments: ShipmentRepository,
    private val quotes: DeliveryQuoteRepository,
    private val events: TrackingEventRepository,
    private val postalShipments: PostalShipmentProvider,
    private val transactions: TransactionManager,
    private val access: AccessPolicy,
    private val clock: Clock,
) {
    fun create(
        userId: UserId,
        command: CreateShipmentCommand,
    ): Shipment {
        val (quote, createdAt) =
            transactions.execute {
                access.requireRole(userId, UserRole.CLIENT)
                val quote = quotes.findById(command.quoteId) ?: throw EntityNotFound("Quote")
                if (quote.userId != userId) throw AccessDenied()
                val now = clock.instant()
                Shipment.validateCreation(userId, command.from, command.to, quote, now)
                quote to now
            }
        val id = ShipmentId.random()
        val trackingNumber =
            postalShipments.create(
                PostalShipmentOrder(
                    orderNumber = id.value.toString(),
                    recipient = command.recipient,
                    from = command.from,
                    to = command.to,
                    parcel = quote.request.parcel,
                    productCode = quote.productCode,
                ),
            )
        return transactions.execute {
            access.requireRole(userId, UserRole.CLIENT)
            val currentQuote = quotes.findById(command.quoteId) ?: throw EntityNotFound("Quote")
            if (currentQuote.userId != userId) throw AccessDenied()
            val shipment =
                Shipment.create(
                    id = id,
                    trackingNumber = trackingNumber,
                    senderId = userId,
                    recipient = command.recipient,
                    from = command.from,
                    to = command.to,
                    quote = currentQuote,
                    at = createdAt,
                )
            saveWithEvent(shipment, command.from.postalCode.value)
            shipment
        }
    }

    fun accept(
        userId: UserId,
        shipmentId: ShipmentId,
        weight: WeightGrams,
        location: String,
    ): Shipment =
        update(userId, shipmentId, UserRole.OPERATOR, location) { shipment, now ->
            shipment.accept(weight, now)
        }

    fun send(
        userId: UserId,
        shipmentId: ShipmentId,
        location: String,
    ): Shipment =
        update(userId, shipmentId, UserRole.COURIER, location) { shipment, now ->
            shipment.send(now)
        }

    fun changeExpectedDelivery(
        userId: UserId,
        shipmentId: ShipmentId,
        date: LocalDate,
        location: String,
    ): Shipment =
        update(userId, shipmentId, UserRole.COURIER, location) { shipment, now ->
            require(!date.isBefore(LocalDate.now(clock))) { "Expected delivery date cannot be in the past" }
            shipment.changeExpectedDelivery(date, now)
        }

    private fun update(
        userId: UserId,
        shipmentId: ShipmentId,
        role: UserRole,
        location: String,
        action: (Shipment, Instant) -> Unit,
    ): Shipment =
        transactions.execute {
            access.requireRole(userId, role)
            val shipment = shipments.findByIdForUpdate(shipmentId) ?: throw EntityNotFound("Shipment")
            action(shipment, clock.instant())
            saveWithEvent(shipment, location)
            shipment
        }

    private fun saveWithEvent(
        shipment: Shipment,
        location: String,
    ) {
        val event = TrackingEvent.record(TrackingEventId.random(), shipment, location)
        shipments.save(shipment)
        events.save(event)
    }
}
