package ru.posttrack.app.infrastructure.russianpost

class TrackingProviderUnavailable : RuntimeException("Russian Post tracking API credentials are not configured")

class TrackingProviderFailure(
    cause: Throwable? = null,
) : RuntimeException("Russian Post could not return tracking history", cause)
