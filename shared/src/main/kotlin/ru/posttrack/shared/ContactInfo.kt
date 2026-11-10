package ru.posttrack.shared

@JvmInline
value class EmailAddress private constructor(
    val value: String,
) {
    companion object {
        private val EMAIL_PATTERN = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        fun of(raw: String): EmailAddress {
            val normalized = raw.trim().lowercase()
            if (normalized.length > 320 || !normalized.matches(EMAIL_PATTERN)) {
                throw InvalidValue("email", "must be a valid email address")
            }
            return EmailAddress(normalized)
        }
    }
}

@JvmInline
value class PhoneNumber private constructor(
    val value: String,
) {
    companion object {
        private val E164_PATTERN = Regex("^\\+[1-9]\\d{7,14}$")

        fun of(raw: String): PhoneNumber {
            val normalized = raw.filterNot(Char::isWhitespace)
            if (!normalized.matches(E164_PATTERN)) {
                throw InvalidValue("phone", "must use E.164 format, for example +79991234567")
            }
            return PhoneNumber(normalized)
        }
    }
}
