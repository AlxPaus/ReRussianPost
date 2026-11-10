package ru.posttrack.postgres

import ru.posttrack.shipment.TrackingNumber
import ru.posttrack.tracking.PostalTrackingEvent
import ru.posttrack.tracking.PostalTrackingEventRepository
import java.sql.ResultSet

class PostgresPostalTrackingEventRepository(
    private val database: PostgresDatabase,
) : PostalTrackingEventRepository {
    override fun findByTrackingNumber(trackingNumber: TrackingNumber): List<PostalTrackingEvent> {
        val sql = "SELECT * FROM posttrack.postal_tracking_events WHERE tracking_number = ? ORDER BY occurred_at"
        return database.connection().prepareStatement(sql).use { statement ->
            statement.setString(1, trackingNumber.value)
            statement.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(rows.toPostalTrackingEvent())
                }
            }
        }
    }

    override fun saveAll(events: List<PostalTrackingEvent>) {
        val sql =
            """
            INSERT INTO posttrack.postal_tracking_events
                (tracking_number, operation_type, operation_attribute, status, location, occurred_at)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT DO NOTHING
            """.trimIndent()
        database.connection().prepareStatement(sql).use { statement ->
            events.forEach { event ->
                statement.setString(1, event.trackingNumber.value)
                statement.setInt(2, event.operationType)
                statement.setInt(3, event.operationAttribute)
                statement.setString(4, event.status)
                statement.setString(5, event.location)
                statement.setTimestamp(6, java.sql.Timestamp.from(event.occurredAt))
                statement.addBatch()
            }
            statement.executeBatch()
        }
    }
}

private fun ResultSet.toPostalTrackingEvent(): PostalTrackingEvent =
    PostalTrackingEvent(
        trackingNumber = TrackingNumber.of(getString("tracking_number")),
        operationType = getInt("operation_type"),
        operationAttribute = getInt("operation_attribute"),
        status = getString("status"),
        location = getString("location"),
        occurredAt = getTimestamp("occurred_at").toInstant(),
    )
