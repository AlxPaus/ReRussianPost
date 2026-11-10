package ru.posttrack.pricing

fun interface DeliveryQuoteProvider {
    fun calculate(request: QuoteRequest): QuoteCalculation
}
