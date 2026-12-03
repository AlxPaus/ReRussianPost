package ru.posttrack.history

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.apache.kafka.clients.consumer.CloseOptions
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.serialization.ByteArrayDeserializer
import org.apache.kafka.common.serialization.StringDeserializer
import org.slf4j.LoggerFactory
import ru.posttrack.contract.SHIPMENT_EVENTS_TOPIC
import ru.posttrack.contract.ShipmentEvent
import ru.posttrack.contract.toDomain
import ru.posttrack.postgres.ShipmentTimeline
import java.time.Duration

class TimelineConsumer(
    private val brokers: String,
    private val timeline: ShipmentTimeline,
) {
    suspend fun run() {
        while (currentCoroutineContext().isActive) {
            try {
                consume()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                LoggerFactory.getLogger(javaClass).warn("Retrying shipment event consumption", error)
                delay(1000)
            }
        }
    }

    private suspend fun consume() {
        val config =
            mapOf(
                "bootstrap.servers" to brokers,
                "group.id" to "posttrack-tracking-v1",
                "enable.auto.commit" to false,
                "auto.offset.reset" to "earliest",
                "max.poll.records" to 100,
                "default.api.timeout.ms" to 5000,
            )
        val consumer = KafkaConsumer(config, StringDeserializer(), ByteArrayDeserializer())
        try {
            consumer.subscribe(listOf(SHIPMENT_EVENTS_TOPIC))
            while (currentCoroutineContext().isActive) {
                val records = consumer.poll(Duration.ofMillis(500))
                if (!records.isEmpty) {
                    timeline.append(events = records.map { ShipmentEvent.parseFrom(it.value()).toDomain() })
                    consumer.commitSync()
                }
            }
        } finally {
            consumer.close(CloseOptions.timeout(Duration.ofSeconds(3)))
        }
    }
}
