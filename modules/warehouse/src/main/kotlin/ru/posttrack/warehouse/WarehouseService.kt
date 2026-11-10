package ru.posttrack.warehouse

import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentStatus
import java.time.Instant

class WarehouseService {
    fun place(
        shipment: Shipment,
        storageCell: StorageCell,
        at: Instant,
    ) {
        require(shipment.status == ShipmentStatus.IN_TRANSIT) { "Shipment is not in transit" }
        require(storageCell.postOffice == shipment.to.postalCode) { "Storage cell belongs to another post office" }
        require(storageCell.occupiedBy == null) { "Storage cell is occupied" }
        require(!at.isBefore(shipment.updatedAt)) { "Placement time cannot precede shipment update" }
        shipment.makeReadyForPickup(at)
        storageCell.occupy(shipment)
    }
}
