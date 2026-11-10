package ru.posttrack.pricing

import java.util.UUID

@JvmInline
value class QuoteId(
    val value: UUID,
) {
    companion object {
        fun random(): QuoteId = QuoteId(UUID.randomUUID())
    }
}
