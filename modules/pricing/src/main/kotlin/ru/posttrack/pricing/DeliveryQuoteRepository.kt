package ru.posttrack.pricing


interface DeliveryQuoteRepository {
    fun findById(id: QuoteId): DeliveryQuote?

    fun save(quote: DeliveryQuote)
}
