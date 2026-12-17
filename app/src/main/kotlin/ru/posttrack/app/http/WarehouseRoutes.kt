package ru.posttrack.app.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.posttrack.app.AppComponents
import ru.posttrack.shared.PostalCode
import ru.posttrack.warehouse.StorageCellId

internal fun Route.warehouseRoutes(services: AppComponents) {
    get("/storage-cells/available/{postOffice}") {
        val postOffice = PostalCode(call.parameters["postOffice"].orEmpty())
        val cell = withContext(Dispatchers.IO) { services.warehouse.availableCell(call.userId(), postOffice) }
        call.respond(cell.toResponse())
    }
    route("/shipments/{id}") {
        get("/storage-cell") {
            val cell = withContext(Dispatchers.IO) { services.warehouse.findCell(call.userId(), call.shipmentId()) }
            call.respond(cell.toResponse())
        }
        put("/storage-cell") {
            val request = call.receive<PlaceShipmentRequest>()
            val shipment =
                withContext(Dispatchers.IO) {
                    services.warehouse.place(call.userId(), call.shipmentId(), StorageCellId(parseUuid(request.cellId)))
                }
            call.respond(shipment.toResponse())
        }
        post("/pickup-code") {
            val code =
                withContext(Dispatchers.IO) {
                    services.warehouse.issuePickupCode(call.userId(), call.shipmentId())
                }
            call.respond(HttpStatusCode.Created, PickupCodeDto(code))
        }
        post("/deliver") {
            val request = call.receive<PickupCodeDto>()
            val delivered =
                withContext(Dispatchers.IO) {
                    services.warehouse.deliver(call.userId(), call.shipmentId(), request.code)
                }
            call.respond(
                if (delivered) HttpStatusCode.OK else HttpStatusCode.UnprocessableEntity,
                DeliveryResponse(delivered),
            )
        }
    }
    post("/storage-cells") {
        val request = call.receive<CreateCellRequest>()
        val cell =
            withContext(Dispatchers.IO) {
                services.warehouse.createCell(
                    call.userId(),
                    PostalCode(request.postOffice),
                    request.rack,
                    request.shelf,
                    request.cell,
                )
            }
        call.respond(HttpStatusCode.Created, cell.toResponse())
    }
}
