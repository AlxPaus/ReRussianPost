package ru.posttrack.pricing

import java.time.LocalDate

data class QuoteCalculation(
    val price: Money,
    val deliveryFrom: LocalDate,
    val deliveryTo: LocalDate,
    val provider: String,
    val productCode: String,
) {
    init {
        require(!deliveryTo.isBefore(deliveryFrom)) { "Invalid delivery period" }
        require(provider.isNotBlank() && provider.length <= 64) { "Invalid quote provider" }
        require(productCode.isNotBlank() && productCode.length <= 64) { "Invalid product code" }
    }
}
