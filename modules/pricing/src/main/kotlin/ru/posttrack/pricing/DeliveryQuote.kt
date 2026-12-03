package ru.posttrack.pricing

import ru.posttrack.identity.UserId
import java.time.Instant
import java.time.LocalDate

data class DeliveryQuote(
    val id: QuoteId,
    val userId: UserId,
    val request: QuoteRequest,
    val price: Money,
    val deliveryFrom: LocalDate,
    val deliveryTo: LocalDate,
    val provider: String,
    val productCode: String,
    val createdAt: Instant,
    val expiresAt: Instant,
) {
    init {
        require(!deliveryTo.isBefore(deliveryFrom)) { "Invalid delivery period" }
        require(expiresAt.isAfter(createdAt)) { "Quote expiration must be after creation" }
        require(provider.isNotBlank() && provider.length <= 64) { "Invalid quote provider" }
        require(productCode.isNotBlank() && productCode.length <= 64) { "Invalid product code" }
    }

    fun isExpired(at: Instant): Boolean = !at.isBefore(expiresAt)

    companion object {
        fun create(
            id: QuoteId,
            userId: UserId,
            request: QuoteRequest,
            calculation: QuoteCalculation,
            createdAt: Instant,
            expiresAt: Instant,
        ): DeliveryQuote =
            DeliveryQuote(
                id = id,
                userId = userId,
                request = request,
                price = calculation.price,
                deliveryFrom = calculation.deliveryFrom,
                deliveryTo = calculation.deliveryTo,
                provider = calculation.provider,
                productCode = calculation.productCode,
                createdAt = createdAt,
                expiresAt = expiresAt,
            )
    }
}
