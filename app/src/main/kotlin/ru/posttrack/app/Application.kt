package ru.posttrack.app

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import ru.posttrack.app.http.RequestDrain
import ru.posttrack.app.http.apiRoutes
import ru.posttrack.app.http.configureApiErrors
import ru.posttrack.app.infrastructure.HmacPickupCodeHasher
import ru.posttrack.app.infrastructure.OutboxPublisher
import ru.posttrack.app.infrastructure.TrackingClient
import ru.posttrack.app.infrastructure.russianpost.RussianPostQuoteProvider
import ru.posttrack.app.infrastructure.russianpost.RussianPostShipmentProvider
import ru.posttrack.app.infrastructure.russianpost.russianPostClient
import ru.posttrack.postgres.DatabaseConfig
import ru.posttrack.postgres.DatabaseHealth
import ru.posttrack.postgres.PostgresDatabase
import ru.posttrack.postgres.TrackingOutbox
import ru.posttrack.shared.runUntilShutdown
import java.time.Clock

fun main() =
    runUntilShutdown { awaitShutdown ->
        System.setProperty("io.ktor.server.engine.ShutdownHook", "false")
        val environment = System.getenv()
        val clock = Clock.systemUTC()
        val codeHasher = HmacPickupCodeHasher(requireNotNull(environment["PICKUP_CODE_SECRET"]) { "PICKUP_CODE_SECRET is required" })
        PostgresDatabase.connect(DatabaseConfig.fromEnvironment(environment)).use { database ->
            database.migrate()
            russianPostClient().use { httpClient ->
                val postalBaseUrl = environment["RUSSIAN_POST_BASE_URL"] ?: "https://otpravka-api.pochta.ru"
                val provider =
                    RussianPostQuoteProvider(
                        httpClient,
                        environment["RUSSIAN_POST_TOKEN"],
                        environment["RUSSIAN_POST_USER_KEY"],
                        clock,
                        postalBaseUrl,
                    )
                val shipmentProvider =
                    RussianPostShipmentProvider(
                        httpClient,
                        environment["RUSSIAN_POST_TOKEN"],
                        environment["RUSSIAN_POST_USER_KEY"],
                        postalBaseUrl,
                    )
                TrackingClient(environment.getValue("TRACKING_GRPC_TARGET")).use { trackingProvider ->
                    val components = AppComponents(database, provider, shipmentProvider, trackingProvider, codeHasher, clock)
                    val drain = RequestDrain()
                    val server =
                        embeddedServer(
                            factory = CIO,
                            host = environment["APP_HOST"] ?: "0.0.0.0",
                            port = environment["APP_PORT"]?.toIntOrNull() ?: 8080,
                            module = {
                                drain.install(this)
                                postTrackModule(database, components)
                            },
                        ).start(wait = false)
                    runBlocking {
                        val publisher =
                            launch(Dispatchers.IO) {
                                OutboxPublisher(environment.getValue("KAFKA_BROKERS"), TrackingOutbox(database)).run()
                            }
                        try {
                            awaitShutdown()
                        } finally {
                            drain.awaitCompletion()
                            server.stop(gracePeriodMillis = 1000, timeoutMillis = 5000)
                            publisher.cancelAndJoin()
                        }
                    }
                }
            }
        }
    }

fun Application.postTrackModule(
    databaseHealth: DatabaseHealth,
    components: AppComponents,
) {
    install(CallLogging) {
        level = Level.INFO
        filter { call -> !call.request.path().startsWith("/health") }
        format { call -> "${call.request.local.method.value} ${call.request.path()} ${call.response.status()?.value}" }
    }
    install(ContentNegotiation) {
        json(
            Json {
                explicitNulls = false
            },
        )
    }
    configureApiErrors()

    routing {
        apiRoutes(components)
        get("/health/live") {
            call.respond(HealthResponse(status = "UP"))
        }
        get("/health/ready") {
            if (withContext(Dispatchers.IO) { databaseHealth.isReady() }) {
                call.respond(HealthResponse(status = "UP"))
            } else {
                call.respond(HttpStatusCode.ServiceUnavailable, HealthResponse(status = "DOWN"))
            }
        }
    }
}

@Serializable
data class HealthResponse(
    val status: String,
)
