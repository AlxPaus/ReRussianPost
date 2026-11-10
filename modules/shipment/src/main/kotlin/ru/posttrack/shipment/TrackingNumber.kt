package ru.posttrack.shipment

import ru.posttrack.shared.InvalidValue

@JvmInline
value class TrackingNumber private constructor(
    val value: String,
) {
    companion object {
        private val TRACKING_NUMBER_PATTERN = Regex("(?:[0-9]{14}|[A-Z]{2}[0-9]{9}[A-Z]{2})")
        private val STORED_TRACKING_NUMBER_PATTERN = Regex("[A-Z0-9]{10,32}")

        fun of(raw: String): TrackingNumber {
            val normalized = raw.trim().uppercase()
            if (!normalized.matches(TRACKING_NUMBER_PATTERN)) {
                throw InvalidValue("trackingNumber", "must be a 14-digit domestic or 13-character S10 tracking number")
            }
            return TrackingNumber(normalized)
        }

        fun restore(raw: String): TrackingNumber {
            val normalized = raw.trim().uppercase()
            require(normalized.matches(STORED_TRACKING_NUMBER_PATTERN)) { "Stored tracking number is invalid" }
            return TrackingNumber(normalized)
        }
    }
}
