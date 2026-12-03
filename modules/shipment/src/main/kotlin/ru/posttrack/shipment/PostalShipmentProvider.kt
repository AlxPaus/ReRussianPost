package ru.posttrack.shipment

import ru.posttrack.pricing.ParcelParameters

data class PostalShipmentOrder(
    val orderNumber: String,
    val recipient: Recipient,
    val from: PostalAddress,
    val to: PostalAddress,
    val parcel: ParcelParameters,
    val productCode: String,
)

fun interface PostalShipmentProvider {
    fun create(order: PostalShipmentOrder): TrackingNumber
}
