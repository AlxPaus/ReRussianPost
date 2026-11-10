package ru.posttrack.app.http

import io.ktor.server.routing.Route
import io.ktor.server.routing.route
import ru.posttrack.app.AppComponents

fun Route.apiRoutes(services: AppComponents) {
    route("/api/v1") {
        pricingRoutes(services)
        shipmentRoutes(services)
        trackingRoutes(services)
        warehouseRoutes(services)
    }
}
