package ru.posttrack.app.infrastructure.russianpost

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.posttrack.shipment.PostalAddress
import ru.posttrack.shipment.PostalShipmentOrder
import ru.posttrack.shipment.PostalShipmentProvider
import ru.posttrack.shipment.TrackingNumber
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration

class RussianPostShipmentProvider(
    private val client: HttpClient,
    private val token: String?,
    private val userKey: String?,
    private val baseUrl: String,
) : PostalShipmentProvider {
    override fun create(order: PostalShipmentOrder): TrackingNumber {
        if (token.isNullOrBlank() || userKey.isNullOrBlank()) throw ShipmentProviderUnavailable()
        val destination = order.to.postalComponents()
        val nameParts =
            order.recipient.fullName
                .trim()
                .split(WHITESPACE)
        val requestOrder =
            OtpravkaOrder(
                orderNumber = order.orderNumber,
                mailType = order.productCode,
                mass = order.parcel.weight.value,
                recipientName = order.recipient.fullName,
                surname = nameParts.first(),
                givenName = nameParts.getOrElse(1) { nameParts.first() },
                middleName = nameParts.drop(2).joinToString(" ").ifBlank { null },
                recipientPhone =
                    order.recipient.phone.value
                        .filter(Char::isDigit)
                        .toLong(),
                indexTo =
                    order.to.postalCode.value
                        .toInt(),
                regionTo = order.to.region,
                placeTo = order.to.city,
                streetTo = destination.street,
                houseTo = destination.house,
                roomTo = destination.room,
                rawAddress = order.to.addressLine,
                postOfficeCode = order.from.postalCode.value,
                dimension =
                    OtpravkaDimensions(
                        order.parcel.dimensions.length,
                        order.parcel.dimensions.width,
                        order.parcel.dimensions.height,
                    ),
            )
        val ids = createBacklogOrder(requestOrder)
        addToBatch(ids)
        return findBarcode(order.orderNumber)
    }

    private fun createBacklogOrder(order: OtpravkaOrder): List<Long> {
        val response =
            request(
                path = "/1.0/user/backlog",
                method = "PUT",
                body = JSON.encodeToString(listOf(order)),
            )
        if (response.statusCode() == 400 || response.statusCode() == 422) {
            throw IllegalArgumentException("Russian Post rejected the shipment details")
        }
        ensureSuccess(response)
        val result = decode<OtpravkaResult>(response.body())
        val ids = result.resultIds.orEmpty()
        if (result.errors.orEmpty().isNotEmpty()) {
            throw IllegalArgumentException("Russian Post rejected the shipment details")
        }
        if (ids.isEmpty()) throw ShipmentProviderFailure()
        return ids
    }

    private fun addToBatch(ids: List<Long>) {
        val response =
            request(
                path = "/1.0/user/shipment",
                method = "POST",
                body = JSON.encodeToString(ids),
            )
        if (response.statusCode() == 400 || response.statusCode() == 422) {
            throw IllegalArgumentException("Russian Post could not add the shipment to a batch")
        }
        ensureSuccess(response)
        val result = decode<OtpravkaResult>(response.body())
        if (result.errors.orEmpty().isNotEmpty()) {
            throw IllegalArgumentException("Russian Post could not add the shipment to a batch")
        }
    }

    private fun findBarcode(orderNumber: String): TrackingNumber {
        val query = URLEncoder.encode(orderNumber, StandardCharsets.UTF_8)
        val response = request("/1.0/shipment/search?query=$query", "GET")
        ensureSuccess(response)
        val orders = decode<List<OtpravkaOrderResult>>(response.body())
        val barcode =
            orders.firstOrNull { it.orderNumber == orderNumber }?.barcode
                ?: throw ShipmentProviderFailure()
        return try {
            TrackingNumber.of(barcode)
        } catch (error: IllegalArgumentException) {
            throw ShipmentProviderFailure(error)
        }
    }

    private fun request(
        path: String,
        method: String,
        body: String? = null,
    ): HttpResponse<String> {
        val builder =
            HttpRequest
                .newBuilder(URI.create("$baseUrl$path"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "AccessToken $token")
                .header("X-User-Authorization", "Basic $userKey")
                .header("Content-Type", "application/json;charset=UTF-8")
        val request =
            when (method) {
                "GET" -> builder.GET().build()
                else -> builder.method(method, HttpRequest.BodyPublishers.ofString(requireNotNull(body))).build()
            }
        return try {
            client.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw ShipmentProviderFailure(error)
        } catch (error: Exception) {
            throw ShipmentProviderFailure(error)
        }
    }

    private fun ensureSuccess(response: HttpResponse<String>) {
        if (response.statusCode() !in 200..299) throw ShipmentProviderFailure()
    }

    private inline fun <reified T> decode(body: String): T =
        try {
            JSON.decodeFromString(body)
        } catch (error: Exception) {
            throw ShipmentProviderFailure(error)
        }

    private fun PostalAddress.postalComponents(): PostalAddressParts {
        val street = street?.takeIf(String::isNotBlank)
        val house = house?.takeIf(String::isNotBlank)
        if (street != null && house != null) return PostalAddressParts(street, house, room)
        val match =
            ADDRESS_PATTERN.matchEntire(addressLine.trim())
                ?: throw IllegalArgumentException("Destination address must include a street and a house number")
        return PostalAddressParts(
            street = street ?: match.groupValues[1].trim().trimEnd(',', ' '),
            house = house ?: match.groupValues[2],
            room = room ?: match.groups[3]?.value,
        )
    }

    companion object {
        private val WHITESPACE = Regex("\\s+")
        private val ADDRESS_PATTERN =
            Regex(
                "(.+?)[, ]+(?:д\\.?\\s*)?(\\d+[А-ЯA-Z]?(?:/\\d+)?)(?:[, ]+(?:кв\\.?\\s*)(\\d+))?",
                RegexOption.IGNORE_CASE,
            )
        private val JSON =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
            }
    }
}

private data class PostalAddressParts(
    val street: String,
    val house: String,
    val room: String?,
)

@Serializable
private data class OtpravkaOrder(
    @SerialName("order-num") val orderNumber: String,
    @SerialName("mail-type") val mailType: String,
    @SerialName("mail-category") val mailCategory: String = "ORDERED",
    @SerialName("mail-direct") val mailDirect: Int = 643,
    val mass: Int,
    @SerialName("recipient-name") val recipientName: String,
    @SerialName("given-name") val givenName: String,
    @SerialName("middle-name") val middleName: String? = null,
    val surname: String,
    @SerialName("tel-address") val recipientPhone: Long,
    @SerialName("address-type-to") val addressTypeTo: String = "DEFAULT",
    @SerialName("index-to") val indexTo: Int,
    @SerialName("region-to") val regionTo: String,
    @SerialName("place-to") val placeTo: String,
    @SerialName("street-to") val streetTo: String,
    @SerialName("house-to") val houseTo: String,
    @SerialName("room-to") val roomTo: String? = null,
    @SerialName("raw-address") val rawAddress: String,
    @SerialName("postoffice-code") val postOfficeCode: String,
    @SerialName("payment-method") val paymentMethod: String = "CASHLESS",
    @SerialName("transport-type") val transportType: String = "SURFACE",
    @SerialName("tariff-count") val tariffCount: Int = 1,
    val fragile: Boolean = false,
    val dimension: OtpravkaDimensions,
)

@Serializable
private data class OtpravkaDimensions(
    val length: Int,
    val width: Int,
    val height: Int,
)

@Serializable
private data class OtpravkaResult(
    @SerialName("result-ids") val resultIds: List<Long>? = null,
    val errors: List<JsonError>? = null,
)

@Serializable
private data class JsonError(
    @SerialName("error-code") val code: String? = null,
    @SerialName("error-description") val description: String? = null,
)

@Serializable
private data class OtpravkaOrderResult(
    @SerialName("order-num") val orderNumber: String? = null,
    val barcode: String? = null,
)
