package ru.posttrack.postgres

import ru.posttrack.shipment.ShipmentId
import ru.posttrack.tracking.TrackingEvent
import java.sql.Timestamp

class ShipmentTimeline(
    private val database: PostgresDatabase,
) {
    fun append(events: List<TrackingEvent>) {
        val insert =
            """
            INSERT INTO tracking.shipment_events (id, shipment_id, status, location, occurred_at, expected_delivery_date)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO NOTHING
            """.trimIndent()
        database.execute {
            database.connection().prepareStatement(insert).use { statement ->
                for (event in events) {
                    statement.setObject(1, event.id.value)
                    statement.setObject(2, event.shipmentId.value)
                    statement.setString(3, event.status.name)
                    statement.setString(4, event.location)
                    statement.setTimestamp(5, Timestamp.from(event.occurredAt))
                    statement.setObject(6, event.expectedDeliveryDate)
                    statement.addBatch()
                }
                statement.executeBatch()
            }
        }
    }

    fun history(id: ShipmentId): List<TrackingEvent> =
        database.execute {
            database
                .connection()
                .prepareStatement(
                    "SELECT * FROM tracking.shipment_events WHERE shipment_id = ? ORDER BY occurred_at, id",
                ).use { statement ->
                    statement.setObject(1, id.value)
                    statement.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.toTrackingEvent()) } }
                }
        }
}
