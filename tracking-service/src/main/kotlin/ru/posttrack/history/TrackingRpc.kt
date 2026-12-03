package ru.posttrack.history

import io.grpc.Status
import io.grpc.stub.StreamObserver
import org.slf4j.LoggerFactory
import ru.posttrack.contract.PostalHistoryReply
import ru.posttrack.contract.PostalHistoryRequest
import ru.posttrack.contract.PostalOperation
import ru.posttrack.contract.TimelineReply
import ru.posttrack.contract.TimelineRequest
import ru.posttrack.contract.TrackingGrpc
import ru.posttrack.contract.toMessage
import ru.posttrack.postgres.PostgresDatabase
import ru.posttrack.postgres.PostgresPostalTrackingEventRepository
import ru.posttrack.postgres.ShipmentTimeline
import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.TrackingNumber
import ru.posttrack.tracking.PostalTrackingProvider
import java.sql.SQLException
import java.util.UUID

class TrackingRpc(
    private val database: PostgresDatabase,
    private val provider: PostalTrackingProvider,
    private val timeline: ShipmentTimeline,
) : TrackingGrpc.TrackingImplBase() {
    private val postalEvents = PostgresPostalTrackingEventRepository(database)
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun postalHistory(
        request: PostalHistoryRequest,
        observer: StreamObserver<PostalHistoryReply>,
    ) = respond(observer) {
        val number = TrackingNumber.of(request.trackingNumber)
        val current = provider.findHistory(number)
        val events =
            database.execute {
                postalEvents.saveAll(current)
                postalEvents.findByTrackingNumber(number)
            }
        PostalHistoryReply
            .newBuilder()
            .addAllEvents(
                events.map { event ->
                    PostalOperation
                        .newBuilder()
                        .setOperationType(event.operationType)
                        .setOperationAttribute(event.operationAttribute)
                        .setStatus(event.status)
                        .setLocation(event.location)
                        .setOccurredAt(event.occurredAt.toString())
                        .build()
                },
            ).build()
    }

    override fun timeline(
        request: TimelineRequest,
        observer: StreamObserver<TimelineReply>,
    ) = respond(observer) {
        val events = timeline.history(ShipmentId(UUID.fromString(request.shipmentId)))
        TimelineReply.newBuilder().addAllEvents(events.map { it.toMessage() }).build()
    }

    private fun <T> respond(
        observer: StreamObserver<T>,
        read: () -> T,
    ) {
        val result =
            try {
                read()
            } catch (error: Exception) {
                val status =
                    when (error) {
                        is IllegalArgumentException -> Status.INVALID_ARGUMENT
                        is TrackingProviderUnavailable -> Status.FAILED_PRECONDITION
                        is TrackingProviderFailure -> Status.UNKNOWN
                        is SQLException -> Status.UNAVAILABLE
                        else -> Status.INTERNAL
                    }
                logger.warn("Tracking request failed ({})", status.code, error)
                observer.onError(status.asRuntimeException())
                return
            }
        observer.onNext(result)
        observer.onCompleted()
    }
}
