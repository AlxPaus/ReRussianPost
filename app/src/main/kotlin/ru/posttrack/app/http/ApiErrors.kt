package ru.posttrack.app.http

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.UnsupportedMediaTypeException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import ru.posttrack.app.application.AccessDenied
import ru.posttrack.app.application.EntityNotFound
import ru.posttrack.app.infrastructure.TrackingFailure
import ru.posttrack.app.infrastructure.TrackingTimeout
import ru.posttrack.app.infrastructure.TrackingUnavailable
import ru.posttrack.app.infrastructure.russianpost.QuoteProviderFailure
import ru.posttrack.app.infrastructure.russianpost.QuoteProviderUnavailable
import ru.posttrack.app.infrastructure.russianpost.ShipmentProviderFailure
import ru.posttrack.app.infrastructure.russianpost.ShipmentProviderUnavailable
import java.sql.SQLException
import java.sql.SQLTransientConnectionException
import java.time.format.DateTimeParseException

fun Application.configureApiErrors() {
    val logger = log
    install(StatusPages) {
        exception<BadRequestException> { call, _ ->
            val status = HttpStatusCode.BadRequest
            call.respond(status, problem(status, "Invalid request body or missing required parameter"))
        }
        exception<UnsupportedMediaTypeException> { call, _ ->
            val status = HttpStatusCode.UnsupportedMediaType
            call.respond(status, problem(status, "Content-Type must be application/json"))
        }
        exception<IllegalArgumentException> { call, cause ->
            val status = HttpStatusCode.UnprocessableEntity
            call.respond(status, problem(status, cause.message ?: "Invalid value"))
        }
        exception<DateTimeParseException> { call, _ ->
            val status = HttpStatusCode.UnprocessableEntity
            call.respond(status, problem(status, "Date must use YYYY-MM-DD format"))
        }
        exception<EntityNotFound> { call, cause ->
            val status = HttpStatusCode.NotFound
            call.respond(status, problem(status, cause.message!!))
        }
        exception<AccessDenied> { call, _ ->
            val status = HttpStatusCode.Forbidden
            call.respond(status, problem(status, "Access denied"))
        }
        exception<QuoteProviderUnavailable> { call, cause ->
            val status = HttpStatusCode.ServiceUnavailable
            call.respond(status, problem(status, cause.message!!))
        }
        exception<QuoteProviderFailure> { call, cause ->
            logger.warn("Delivery quote provider failed", cause)
            val status = HttpStatusCode.BadGateway
            call.respond(status, problem(status, cause.message!!))
        }
        exception<TrackingTimeout> { call, cause ->
            val status = HttpStatusCode.GatewayTimeout
            call.respond(status, problem(status, cause.message!!))
        }
        exception<TrackingUnavailable> { call, cause ->
            val status = HttpStatusCode.ServiceUnavailable
            call.respond(status, problem(status, cause.message!!))
        }
        exception<TrackingFailure> { call, cause ->
            logger.warn("Russian Post tracking provider failed", cause)
            val status = HttpStatusCode.BadGateway
            call.respond(status, problem(status, cause.message!!))
        }
        exception<ShipmentProviderUnavailable> { call, cause ->
            val status = HttpStatusCode.ServiceUnavailable
            call.respond(status, problem(status, cause.message!!))
        }
        exception<ShipmentProviderFailure> { call, cause ->
            logger.warn("Russian Post shipment provider failed", cause)
            val status = HttpStatusCode.BadGateway
            call.respond(status, problem(status, cause.message!!))
        }
        exception<SQLException> { call, cause ->
            if (cause.sqlState == "23505") {
                val status = HttpStatusCode.Conflict
                call.respond(status, problem(status, "An entry with these identifiers already exists"))
            } else {
                if (cause is SQLTransientConnectionException || cause.sqlState?.startsWith("08") == true) {
                    val status = HttpStatusCode.ServiceUnavailable
                    call.respond(status, problem(status, "Database unavailable"))
                    return@exception
                }
                logger.error("Database operation failed", cause)
                val status = HttpStatusCode.InternalServerError
                call.respond(status, problem(status, "Internal server error"))
            }
        }
        exception<Throwable> { call, cause ->
            if (cause is CancellationException) throw cause
            logger.error("Request failed", cause)
            val status = HttpStatusCode.InternalServerError
            call.respond(status, problem(status, "Internal server error"))
        }
        status(HttpStatusCode.NotFound, HttpStatusCode.MethodNotAllowed) { call, status ->
            call.respond(status, problem(status, status.description))
        }
    }
}

private fun problem(
    status: HttpStatusCode,
    detail: String,
): ProblemResponse = ProblemResponse(status.value, status.description, detail)

@Serializable
data class ProblemResponse(
    val status: Int,
    val title: String,
    val detail: String,
)
