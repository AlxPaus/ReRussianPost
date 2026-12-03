package ru.posttrack.app.infrastructure.russianpost

class ShipmentProviderUnavailable : RuntimeException("Russian Post shipment API credentials are not configured")

class ShipmentProviderFailure(
    cause: Throwable? = null,
) : RuntimeException("Russian Post could not create the shipment", cause)
