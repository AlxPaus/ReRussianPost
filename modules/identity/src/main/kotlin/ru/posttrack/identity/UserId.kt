package ru.posttrack.identity

import java.util.UUID

@JvmInline
value class UserId(
    val value: UUID,
) {
    companion object {
        fun random(): UserId = UserId(UUID.randomUUID())
    }
}
