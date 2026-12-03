package ru.posttrack.shared

@JvmInline
value class PostalCode(
    val value: String,
) {
    init {
        if (!value.matches(POSTAL_CODE_PATTERN)) {
            throw InvalidValue("postalCode", "must contain exactly 6 digits")
        }
    }

    companion object {
        private val POSTAL_CODE_PATTERN = Regex("\\d{6}")
    }
}
