package ru.posttrack.app.http

import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import ru.posttrack.identity.UserId
import ru.posttrack.shipment.ShipmentId
import java.util.UUID

internal fun ApplicationCall.userId(): UserId =
    UserId(parseUuid(request.headers["X-User-Id"] ?: throw BadRequestException("X-User-Id is required")))

internal fun ApplicationCall.shipmentId(): ShipmentId =
    ShipmentId(parseUuid(parameters["id"] ?: throw BadRequestException("id is required")))

internal fun parseUuid(value: String): UUID {
    val uuid = UUID.fromString(value)
    require(uuid.toString().equals(value, ignoreCase = true)) { "Invalid UUID" }
    return uuid
}
