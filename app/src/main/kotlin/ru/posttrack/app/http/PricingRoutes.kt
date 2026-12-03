package ru.posttrack.app.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.posttrack.app.AppComponents

internal fun Route.pricingRoutes(services: AppComponents) {
    post("/quotes") {
        val userId = call.userId()
        val request = call.receive<CalculateQuoteRequest>().toDomain()
        val quote = withContext(Dispatchers.IO) { services.pricing.calculate(userId, request) }
        call.respond(HttpStatusCode.Created, quote.toResponse())
    }
}
