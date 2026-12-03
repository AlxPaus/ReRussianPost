package ru.posttrack.app.infrastructure.russianpost

class QuoteProviderUnavailable : RuntimeException("Russian Post API credentials are not configured")

class QuoteProviderFailure(
    cause: Throwable? = null,
) : RuntimeException("Russian Post could not return a delivery quote", cause)
