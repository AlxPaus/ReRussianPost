package ru.posttrack.shipment

import ru.posttrack.shared.EmailAddress
import ru.posttrack.shared.PhoneNumber

data class Recipient(
    val fullName: String,
    val phone: PhoneNumber,
    val email: EmailAddress?,
) {
    init {
        require(fullName.isNotBlank()) { "Recipient name must not be blank" }
        require(fullName.length <= 200) { "Recipient name must not exceed 200 characters" }
    }
}
