package ru.posttrack.app.infrastructure

import io.grpc.ManagedChannelBuilder
import io.grpc.Status
import io.grpc.StatusRuntimeException
import ru.posttrack.contract.PostalHistoryRequest
import ru.posttrack.contract.TimelineRequest
import ru.posttrack.contract.TrackingGrpc
import ru.posttrack.contract.toDomain
import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.TrackingNumber
import ru.posttrack.tracking.PostalTrackingEvent
import ru.posttrack.tracking.PostalTrackingProvider
import ru.posttrack.tracking.TrackingEvent
import java.time.Instant
import java.util.concurrent.TimeUnit

class TrackingUnavailable : RuntimeException("Tracking service unavailable")

class TrackingTimeout : RuntimeException("Tracking service timed out")

class TrackingFailure(
    cause: Throwable,
) : RuntimeException("Tracking service could not return history", cause)

class TrackingClient(
    target: String,
) : PostalTrackingProvider,
    AutoCloseable {
    private val retryPolicy =
        mapOf(
            "maxAttempts" to 3.0,
            "initialBackoff" to "0.1s",
            "maxBackoff" to "1s",
            "backoffMultiplier" to 2.0,
            "retryableStatusCodes" to listOf("UNAVAILABLE"),
        )
    private val methodConfig =
        mapOf(
            "name" to listOf(mapOf("service" to TrackingGrpc.SERVICE_NAME)),
            "retryPolicy" to retryPolicy,
        )
    private val channel =
        ManagedChannelBuilder
            .forTarget(target)
            .usePlaintext()
            .enableRetry()
            .defaultServiceConfig(mapOf("methodConfig" to listOf(methodConfig)))
            .build()
    private val stub = TrackingGrpc.newBlockingStub(channel)

    override fun findHistory(trackingNumber: TrackingNumber): List<PostalTrackingEvent> =
        call {
            val request = PostalHistoryRequest.newBuilder().setTrackingNumber(trackingNumber.value).build()
            stub.withDeadlineAfter(20, TimeUnit.SECONDS).postalHistory(request).eventsList.map {
                PostalTrackingEvent(
                    trackingNumber,
                    it.operationType,
                    it.operationAttribute,
                    it.status,
                    it.location,
                    Instant.parse(it.occurredAt),
                )
            }
        }

    fun timeline(id: ShipmentId): List<TrackingEvent> =
        call {
            val request = TimelineRequest.newBuilder().setShipmentId(id.value.toString()).build()
            stub
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .timeline(request)
                .eventsList
                .map { it.toDomain() }
        }

    private fun <T> call(read: () -> T): T =
        try {
            read()
        } catch (error: StatusRuntimeException) {
            throw when (error.status.code) {
                Status.Code.DEADLINE_EXCEEDED -> TrackingTimeout()
                Status.Code.UNAVAILABLE, Status.Code.FAILED_PRECONDITION -> TrackingUnavailable()
                else -> TrackingFailure(error)
            }
        }

    override fun close() {
        channel.shutdown()
        if (!channel.awaitTermination(3, TimeUnit.SECONDS)) channel.shutdownNow()
    }
}
