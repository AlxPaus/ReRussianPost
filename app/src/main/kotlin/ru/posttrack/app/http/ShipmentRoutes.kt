package ru.posttrack.app.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.posttrack.app.AppComponents
import ru.posttrack.pricing.WeightGrams
import ru.posttrack.shared.PhoneNumber
import java.time.LocalDate

internal fun Route.shipmentRoutes(services: AppComponents) {
    route("/shipments") {
        post {
            val userId = call.userId()
            val command = call.receive<CreateShipmentRequest>().toCommand()
            val shipment = withContext(Dispatchers.IO) { services.shipments.create(userId, command) }
            call.respond(HttpStatusCode.Created, shipment.toResponse())
        }
        get {
            val userId = call.userId()
            val phone = PhoneNumber.of(call.request.queryParameters["phone"] ?: throw BadRequestException("phone is required"))
            val shipments = withContext(Dispatchers.IO) { services.tracking.findByRecipientPhone(userId, phone) }
            call.respond(shipments.map { it.toResponse() })
        }
        route("/{id}") {
            post("/accept") {
                val userId = call.userId()
                val id = call.shipmentId()
                val request = call.receive<AcceptShipmentRequest>()
                val shipment =
                    withContext(Dispatchers.IO) {
                        services.shipments.accept(userId, id, WeightGrams(request.weightGrams), request.location)
                    }
                call.respond(shipment.toResponse())
            }
            post("/send") {
                val userId = call.userId()
                val id = call.shipmentId()
                val request = call.receive<SendShipmentRequest>()
                val shipment = withContext(Dispatchers.IO) { services.shipments.send(userId, id, request.location) }
                call.respond(shipment.toResponse())
            }
            patch("/expected-delivery") {
                val userId = call.userId()
                val id = call.shipmentId()
                val request = call.receive<ChangeDeliveryRequest>()
                val shipment =
                    withContext(Dispatchers.IO) {
                        services.shipments.changeExpectedDelivery(
                            userId,
                            id,
                            LocalDate.parse(request.date),
                            request.location,
                        )
                    }
                call.respond(shipment.toResponse())
            }
        }
    }
}
