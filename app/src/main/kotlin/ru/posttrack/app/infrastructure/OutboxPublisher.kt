package ru.posttrack.app.infrastructure

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.serialization.ByteArraySerializer
import org.apache.kafka.common.serialization.StringSerializer
import org.slf4j.LoggerFactory
import ru.posttrack.contract.SHIPMENT_EVENTS_TOPIC
import ru.posttrack.contract.toMessage
import ru.posttrack.postgres.TrackingOutbox
import java.time.Duration

class OutboxPublisher(
    private val brokers: String,
    private val outbox: TrackingOutbox,
) {
    suspend fun run() {
        while (currentCoroutineContext().isActive) {
            try {
                publishPending()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                LoggerFactory.getLogger(javaClass).warn("Retrying shipment event publication", error)
                delay(1000)
            }
        }
    }

    private suspend fun publishPending() {
        val config =
            mapOf(
                "bootstrap.servers" to brokers,
                "acks" to "all",
                "enable.idempotence" to true,
                "max.block.ms" to 3000,
                "request.timeout.ms" to 3000,
                "delivery.timeout.ms" to 6000,
            )
        val producer = KafkaProducer(config, StringSerializer(), ByteArraySerializer())
        try {
            while (currentCoroutineContext().isActive) {
                val sent =
                    outbox.publishNext { event ->
                        val record =
                            ProducerRecord(SHIPMENT_EVENTS_TOPIC, event.shipmentId.value.toString(), event.toMessage().toByteArray())
                        producer.send(record).get()
                    }
                if (!sent) delay(250)
            }
        } finally {
            producer.close(Duration.ofSeconds(3))
        }
    }
}
