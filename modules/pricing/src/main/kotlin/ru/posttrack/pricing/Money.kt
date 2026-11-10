package ru.posttrack.pricing

import ru.posttrack.shared.InvalidValue
import java.util.Currency

data class Money(
    val amountMinor: Long,
    val currency: Currency = RUB,
) {
    init {
        if (amountMinor < 0) throw InvalidValue("amountMinor", "must not be negative")
    }

    companion object {
        val RUB: Currency = Currency.getInstance("RUB")
    }
}
