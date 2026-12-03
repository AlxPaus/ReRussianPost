package ru.posttrack.warehouse

import ru.posttrack.shipment.ShipmentId

interface PickupCodeRepository {
    fun findByShipmentIdForUpdate(shipmentId: ShipmentId): PickupCode?

    fun save(code: PickupCode)
}
