package ru.posttrack.shared

class InvalidValue(
    field: String,
    reason: String,
) : IllegalArgumentException("Invalid $field: $reason")
