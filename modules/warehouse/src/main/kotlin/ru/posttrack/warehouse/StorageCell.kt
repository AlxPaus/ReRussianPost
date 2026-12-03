package ru.posttrack.warehouse

import ru.posttrack.shared.PostalCode
import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.ShipmentStatus

class StorageCell private constructor(
    val id: StorageCellId,
    val postOffice: PostalCode,
    val rack: Int,
    val shelf: Int,
    val cell: Int,
    occupiedBy: ShipmentId? = null,
) {
    var occupiedBy: ShipmentId? = occupiedBy
        private set

    init {
        require(rack > 0 && shelf > 0 && cell > 0)
    }

    fun occupy(shipment: Shipment) {
        require(shipment.status == ShipmentStatus.READY_FOR_PICKUP) { "Shipment is not ready for pickup" }
        require(shipment.to.postalCode == postOffice) { "Storage cell belongs to another post office" }
        require(occupiedBy == null || occupiedBy == shipment.id) { "Storage cell is occupied" }
        occupiedBy = shipment.id
    }

    fun release(shipmentId: ShipmentId) {
        require(occupiedBy == shipmentId) { "Storage cell belongs to another shipment" }
        occupiedBy = null
    }

    fun isOccupiedBy(shipmentId: ShipmentId): Boolean = occupiedBy == shipmentId

    companion object {
        fun create(
            id: StorageCellId,
            postOffice: PostalCode,
            rack: Int,
            shelf: Int,
            cell: Int,
        ): StorageCell = StorageCell(id, postOffice, rack, shelf, cell)

        fun restore(
            id: StorageCellId,
            postOffice: PostalCode,
            rack: Int,
            shelf: Int,
            cell: Int,
            occupiedBy: ShipmentId?,
        ): StorageCell = StorageCell(id, postOffice, rack, shelf, cell, occupiedBy)
    }
}
