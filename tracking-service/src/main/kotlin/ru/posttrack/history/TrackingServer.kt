package ru.posttrack.history

import io.grpc.ServerBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import ru.posttrack.postgres.DatabaseConfig
import ru.posttrack.postgres.PostgresDatabase
import ru.posttrack.postgres.ShipmentTimeline
import ru.posttrack.shared.runUntilShutdown
import java.net.http.HttpClient
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun main() =
    runUntilShutdown { awaitShutdown ->
        val env = System.getenv()
        PostgresDatabase.connect(DatabaseConfig.fromEnvironment(env)).use { database ->
            database.migrate("tracking", "classpath:db/tracking")
            val timeline = ShipmentTimeline(database)
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build().use { http ->
                val provider =
                    RussianPostTrackingProvider(
                        http,
                        env["RUSSIAN_POST_TRACKING_TOKEN"],
                        env["RUSSIAN_POST_TRACKING_BASE_URL"] ?: "https://postapi.pochta.ru",
                    )
                Executors.newFixedThreadPool(16).use { executor ->
                    val server =
                        ServerBuilder
                            .forPort(env["GRPC_PORT"]?.toInt() ?: 9090)
                            .executor(executor)
                            .addService(TrackingRpc(database, provider, timeline))
                            .build()
                            .start()
                    runBlocking {
                        val consumer = launch(Dispatchers.IO) { TimelineConsumer(env.getValue("KAFKA_BROKERS"), timeline).run() }
                        try {
                            awaitShutdown()
                        } finally {
                            server.shutdown()
                            consumer.cancelAndJoin()
                            if (!server.awaitTermination(20, TimeUnit.SECONDS)) server.shutdownNow()
                        }
                    }
                }
            }
        }
    }
