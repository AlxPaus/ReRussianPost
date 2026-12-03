package ru.posttrack.warehouse

fun interface PickupCodeGenerator {
    fun generate(): String
}

interface PickupCodeHasher {
    fun hash(code: String): String

    fun matches(
        code: String,
        hash: String,
    ): Boolean
}
