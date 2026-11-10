package ru.posttrack.app.http

import kotlinx.serialization.Serializable
import ru.posttrack.shared.PostalCode
import ru.posttrack.pricing.DimensionsCm
import ru.posttrack.pricing.ParcelParameters
import ru.posttrack.pricing.WeightGrams
import ru.posttrack.shipment.PostalAddress

@Serializable
data class ParcelDto(
    val weightGrams: Int,
    val lengthCm: Int,
    val widthCm: Int,
    val heightCm: Int,
) {
    fun toDomain(): ParcelParameters = ParcelParameters(WeightGrams(weightGrams), DimensionsCm(lengthCm, widthCm, heightCm))
}

@Serializable
data class AddressDto(
    val postalCode: String,
    val region: String,
    val city: String,
    val addressLine: String,
    val street: String? = null,
    val house: String? = null,
    val room: String? = null,
) {
    fun toDomain(): PostalAddress = PostalAddress(PostalCode(postalCode), region, city, addressLine, street, house, room)
}

fun ParcelParameters.toDto(): ParcelDto = ParcelDto(weight.value, dimensions.length, dimensions.width, dimensions.height)

fun PostalAddress.toDto(): AddressDto = AddressDto(postalCode.value, region, city, addressLine, street, house, room)
