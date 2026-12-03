package ru.posttrack.app

import io.grpc.ServerBuilder
import io.grpc.Status
import io.grpc.stub.StreamObserver
import ru.posttrack.app.infrastructure.TrackingClient
import ru.posttrack.app.infrastructure.TrackingFailure
import ru.posttrack.app.infrastructure.TrackingTimeout
import ru.posttrack.app.infrastructure.TrackingUnavailable
import ru.posttrack.contract.TimelineReply
import ru.posttrack.contract.TimelineRequest
import ru.posttrack.contract.TrackingGrpc
import ru.posttrack.shipment.ShipmentId
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TrackingClientTest {
    @Test
    fun `повторяет запрос истории после временной недоступности`() {
        val attempts = AtomicInteger()
        withServer({ if (attempts.incrementAndGet() == 1) Status.UNAVAILABLE else Status.OK }) { client ->
            assertTrue(client.timeline(ShipmentId.random()).isEmpty())
            assertEquals(2, attempts.get())
        }
    }

    @Test
    fun `ограничивает повторы при длительной недоступности`() {
        val attempts = AtomicInteger()
        withServer({
            attempts.incrementAndGet()
            Status.UNAVAILABLE
        }) { client ->
            assertFailsWith<TrackingUnavailable> { client.timeline(ShipmentId.random()) }
            assertEquals(3, attempts.get())
        }
    }

    @Test
    fun `различает истечение времени и ошибку почтового провайдера`() {
        withServer({ Status.DEADLINE_EXCEEDED }) { client ->
            assertFailsWith<TrackingTimeout> { client.timeline(ShipmentId.random()) }
        }
        withServer({ Status.UNKNOWN }) { client ->
            assertFailsWith<TrackingFailure> { client.timeline(ShipmentId.random()) }
        }
    }

    private fun withServer(
        status: () -> Status,
        block: (TrackingClient) -> Unit,
    ) {
        val service =
            object : TrackingGrpc.TrackingImplBase() {
                override fun timeline(
                    request: TimelineRequest,
                    observer: StreamObserver<TimelineReply>,
                ) {
                    val result = status()
                    if (result.isOk) {
                        observer.onNext(TimelineReply.getDefaultInstance())
                        observer.onCompleted()
                    } else {
                        observer.onError(result.asRuntimeException())
                    }
                }
            }
        val server =
            ServerBuilder
                .forPort(0)
                .addService(service)
                .build()
                .start()
        try {
            TrackingClient("127.0.0.1:${server.port}").use(block)
        } finally {
            server.shutdownNow().awaitTermination(3, TimeUnit.SECONDS)
        }
    }
}
