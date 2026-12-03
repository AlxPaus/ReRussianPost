package ru.posttrack.app.http

import io.ktor.server.plugins.BadRequestException
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.posttrack.app.AppComponents
import ru.posttrack.shipment.TrackingNumber

internal fun Route.trackingRoutes(services: AppComponents) {
    route("/tracking/{trackingNumber}") {
        get {
            val userId = call.userId()
            val value = call.parameters["trackingNumber"] ?: throw BadRequestException("trackingNumber is required")
            val shipment =
                withContext(Dispatchers.IO) {
                    services.tracking.findShipment(userId, TrackingNumber.of(value))
                }
            call.respond(shipment.toResponse())
        }
        get("/timeline") {
            val userId = call.userId()
            val number = TrackingNumber.of(call.parameters["trackingNumber"] ?: throw BadRequestException("trackingNumber is required"))
            val events = withContext(Dispatchers.IO) { services.tracking.timeline(userId, number) }
            call.respond(events.map { it.toResponse() })
        }
        get("/events") {
            val userId = call.userId()
            val value = call.parameters["trackingNumber"] ?: throw BadRequestException("trackingNumber is required")
            val events =
                withContext(Dispatchers.IO) {
                    services.tracking.history(userId, TrackingNumber.of(value))
                }
            call.respond(events.map { it.toResponse() })
        }
    }
}
