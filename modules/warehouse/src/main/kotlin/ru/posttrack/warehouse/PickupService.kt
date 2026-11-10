package ru.posttrack.warehouse

import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentStatus
import java.time.Instant

class PickupService(
    private val hasher: PickupCodeHasher,
) {
    fun complete(
        shipment: Shipment,
        storageCell: StorageCell,
        pickupCode: PickupCode,
        code: String,
        at: Instant,
    ): Boolean {
        require(shipment.status == ShipmentStatus.READY_FOR_PICKUP) { "Shipment is not ready for pickup" }
        require(storageCell.postOffice == shipment.to.postalCode) { "Storage cell belongs to another post office" }
        require(storageCell.isOccupiedBy(shipment.id)) { "Shipment is not stored in this cell" }
        require(pickupCode.shipmentId == shipment.id) { "Pickup code belongs to another shipment" }
        require(!at.isBefore(shipment.updatedAt)) { "Pickup time cannot precede shipment update" }
        if (!pickupCode.verify(code, hasher, at)) return false
        shipment.deliver(at)
        storageCell.release(shipment.id)
        return true
    }
}
