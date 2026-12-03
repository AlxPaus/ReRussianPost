package ru.posttrack.postgres

import ru.posttrack.tracking.TrackingEvent

class TrackingOutbox(
    private val database: PostgresDatabase,
) {
    fun publishNext(publish: (TrackingEvent) -> Unit): Boolean =
        database.execute {
            val connection = database.connection()
            val select =
                """
                SELECT * FROM posttrack.tracking_events
                WHERE published_at IS NULL
                ORDER BY occurred_at, id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """.trimIndent()
            val event =
                connection.prepareStatement(select).use { statement ->
                    statement.executeQuery().use { rows -> if (rows.next()) rows.toTrackingEvent() else null }
                } ?: return@execute false
            publish(event)
            connection.prepareStatement("UPDATE posttrack.tracking_events SET published_at = now() WHERE id = ?").use {
                it.setObject(1, event.id.value)
                it.executeUpdate()
            }
            true
        }
}
