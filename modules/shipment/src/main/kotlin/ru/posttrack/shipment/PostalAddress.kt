package ru.posttrack.shipment

import ru.posttrack.shared.InvalidValue
import ru.posttrack.shared.PostalCode

data class PostalAddress(
    val postalCode: PostalCode,
    val region: String,
    val city: String,
    val addressLine: String,
    val street: String? = null,
    val house: String? = null,
    val room: String? = null,
) {
    init {
        requireText("region", region)
        requireText("city", city)
        requireText("addressLine", addressLine)
    }
}

private fun requireText(
    field: String,
    value: String,
) {
    if (value.isBlank()) throw InvalidValue(field, "must not be blank")
    if (value.length > 255) throw InvalidValue(field, "must not exceed 255 characters")
}
