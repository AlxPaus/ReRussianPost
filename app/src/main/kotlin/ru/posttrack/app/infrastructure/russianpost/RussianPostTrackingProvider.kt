package ru.posttrack.app.infrastructure.russianpost

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import ru.posttrack.shipment.TrackingNumber
import ru.posttrack.tracking.PostalTrackingEvent
import ru.posttrack.tracking.PostalTrackingProvider
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.OffsetDateTime

class RussianPostTrackingProvider(
    private val client: HttpClient,
    private val token: String?,
) : PostalTrackingProvider {
    override fun findHistory(trackingNumber: TrackingNumber): List<PostalTrackingEvent> {
        if (token.isNullOrBlank()) throw TrackingProviderUnavailable()
        val request =
            HttpRequest
                .newBuilder(URI.create("$TRACKING_URL?barcodeList=${trackingNumber.value}"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "ApiKey $token")
                .header("Content-Type", "application/json")
                .header("Language", "RU")
                .GET()
                .build()
        val response = send(request)
        if (response.statusCode() !in 200..299) throw TrackingProviderFailure()
        return parse(response.body(), trackingNumber)
    }

    private fun send(request: HttpRequest): HttpResponse<String> =
        try {
            client.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw TrackingProviderFailure(error)
        } catch (error: Exception) {
            throw TrackingProviderFailure(error)
        }

    private fun parse(
        body: String,
        trackingNumber: TrackingNumber,
    ): List<PostalTrackingEvent> =
        try {
            val decoded = JSON.parseToJsonElement(body)
            val response =
                when (decoded) {
                    is JsonArray -> decoded.map { JSON.decodeFromJsonElement<TrackingResponse>(it) }
                    else -> listOf(JSON.decodeFromJsonElement<TrackingResponse>(decoded))
                }
            val item =
                response.firstOrNull { it.barcode == trackingNumber.value }
                    ?: response.singleOrNull()?.takeIf { it.barcode == null }
            item?.trackingItemOperationGroupStatuses
                .orEmpty()
                .flatMap { it.originTrackingHistoryItems.orEmpty() }
                .mapNotNull { operation -> operation.toEvent(trackingNumber) }
                .distinctBy { listOf(it.occurredAt, it.operationType, it.operationAttribute, it.status, it.location) }
                .sortedBy { it.occurredAt }
        } catch (error: TrackingProviderFailure) {
            throw error
        } catch (error: Exception) {
            throw TrackingProviderFailure(error)
        }

    private fun TrackingHistoryItem.toEvent(trackingNumber: TrackingNumber): PostalTrackingEvent? {
        val operationStatus =
            humanStatus?.takeIf(String::isNotBlank)
                ?: humanOperationStatus?.takeIf(String::isNotBlank)
                ?: return null
        val eventLocation = listOfNotNull(index, cityName, countryName).distinct().joinToString(", ")
            .ifBlank { description?.takeIf(String::isNotBlank) ?: return null }
        val type = operationType ?: return null
        val attribute = operationAttr ?: return null
        val instant = OffsetDateTime.parse(date).toInstant()
        return PostalTrackingEvent(trackingNumber, type, attribute, operationStatus, eventLocation.take(255), instant)
    }

    companion object {
        private const val TRACKING_URL = "https://postapi.pochta.ru/tracking/api/external/v1/info"
        private val JSON =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
            }
    }
}

@Serializable
private data class TrackingResponse(
    val barcode: String? = null,
    val trackingItemOperationGroupStatuses: List<TrackingOperationGroup>? = null,
)

@Serializable
private data class TrackingOperationGroup(
    val originTrackingHistoryItems: List<TrackingHistoryItem>? = null,
)

@Serializable
private data class TrackingHistoryItem(
    val date: String,
    val humanStatus: String? = null,
    val humanOperationStatus: String? = null,
    val operationAttr: Int? = null,
    val operationType: Int? = null,
    val index: String? = null,
    val cityName: String? = null,
    val countryName: String? = null,
    val description: String? = null,
)
