package ru.posttrack.pricing

import ru.posttrack.shared.PostalCode

data class QuoteRequest(
    val from: PostalCode,
    val to: PostalCode,
    val parcel: ParcelParameters,
    val serviceLevel: ServiceLevel,
)
