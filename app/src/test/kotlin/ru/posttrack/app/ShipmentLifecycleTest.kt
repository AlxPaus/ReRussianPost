package ru.posttrack.app

import ru.posttrack.app.infrastructure.HmacPickupCodeHasher
import ru.posttrack.identity.UserId
import ru.posttrack.pricing.DeliveryQuote
import ru.posttrack.pricing.DimensionsCm
import ru.posttrack.pricing.Money
import ru.posttrack.pricing.ParcelParameters
import ru.posttrack.pricing.QuoteCalculation
import ru.posttrack.pricing.QuoteId
import ru.posttrack.pricing.QuoteRequest
import ru.posttrack.pricing.ServiceLevel
import ru.posttrack.pricing.WeightGrams
import ru.posttrack.shared.PhoneNumber
import ru.posttrack.shared.PostalCode
import ru.posttrack.shipment.PostalAddress
import ru.posttrack.shipment.Recipient
import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.ShipmentStatus
import ru.posttrack.shipment.TrackingNumber
import ru.posttrack.warehouse.PickupCode
import ru.posttrack.warehouse.PickupService
import ru.posttrack.warehouse.StorageCell
import ru.posttrack.warehouse.StorageCellId
import ru.posttrack.warehouse.WarehouseService
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShipmentLifecycleTest {
    private val now = Instant.parse("2026-01-02T12:00:00Z")
    private val sender = UserId.random()
    private val from = PostalAddress(PostalCode("101000"), "Москва", "Москва", "Лесная 1")
    private val to = PostalAddress(PostalCode("190000"), "СПб", "СПб", "Садовая 2")
    private val quote =
        DeliveryQuote.create(
            QuoteId.random(),
            sender,
            QuoteRequest(
                from.postalCode,
                to.postalCode,
                ParcelParameters(WeightGrams(1000), DimensionsCm(20, 15, 10)),
                ServiceLevel.STANDARD,
            ),
            QuoteCalculation(Money(12000), LocalDate.parse("2026-01-03"), LocalDate.parse("2026-01-05"), "POST", "PARCEL"),
            now,
            now.plusSeconds(60),
        )
    private val shipment =
        Shipment.create(
            ShipmentId.random(),
            TrackingNumber.of("12345678901234"),
            sender,
            Recipient("Получатель", PhoneNumber.of("+79990001122"), null),
            from,
            to,
            quote,
            now,
        )

    @Test
    fun `тариф действует только для указанного отправителя и маршрута до срока истечения`() {
        assertFailsWith<IllegalArgumentException> { Shipment.validateCreation(UserId.random(), from, to, quote, now) }
        assertFailsWith<IllegalArgumentException> { Shipment.validateCreation(sender, to, from, quote, now) }
        assertFailsWith<IllegalArgumentException> { Shipment.validateCreation(sender, from, to, quote, quote.expiresAt) }
        Shipment.validateCreation(sender, from, to, quote, quote.expiresAt.minusNanos(1))
    }

    @Test
    fun `приёмка проверяет вес до смены статуса`() {
        assertFailsWith<IllegalArgumentException> { shipment.accept(WeightGrams(1051), now) }
        assertEquals(ShipmentStatus.CREATED, shipment.status)
        assertNull(shipment.actualWeight)
        shipment.accept(WeightGrams(1050), now)
        assertEquals(ShipmentStatus.ACCEPTED, shipment.status)
        assertFailsWith<IllegalArgumentException> { shipment.accept(WeightGrams(1050), now) }
    }

    @Test
    fun `выдача освобождает ячейку только после проверки кода`() {
        val cell = StorageCell.create(StorageCellId.random(), to.postalCode, 1, 2, 3)
        shipment.accept(WeightGrams(1000), now)
        shipment.send(now)
        WarehouseService().place(shipment, cell, now)
        val hasher = HmacPickupCodeHasher("0".repeat(32))
        val issued = PickupCode.issue(shipment, { "123456" }, hasher, now, now.plusSeconds(5))
        val pickup = PickupService(hasher)
        assertFalse(pickup.complete(shipment, cell, issued.pickupCode, "999999", now))
        assertEquals(4, issued.pickupCode.attemptsLeft)
        assertTrue(cell.isOccupiedBy(shipment.id))
        assertFalse(issued.pickupCode.verify(issued.code, hasher, now.plusSeconds(5)))
        assertTrue(pickup.complete(shipment, cell, issued.pickupCode, issued.code, now))
        assertEquals(ShipmentStatus.DELIVERED, shipment.status)
        assertNull(cell.occupiedBy)
        assertFalse(issued.pickupCode.verify(issued.code, hasher, now))
    }
}
