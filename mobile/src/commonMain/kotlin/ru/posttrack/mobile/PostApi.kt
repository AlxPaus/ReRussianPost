package ru.posttrack.mobile

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class Parcel(val weightGrams: Int, val lengthCm: Int, val widthCm: Int, val heightCm: Int)

@Serializable
internal data class Tariff(val from: String, val to: String, val parcel: Parcel, val serviceLevel: String)

@Serializable
internal data class Quote(
    val id: String,
    val priceMinor: Long,
    val currency: String,
    val deliveryFrom: String,
    val deliveryTo: String,
    val parcel: Parcel,
)

@Serializable
internal data class Address(
    val postalCode: String,
    val region: String,
    val city: String,
    val addressLine: String,
    val street: String? = null,
    val house: String? = null,
    val room: String? = null,
)

@Serializable
internal data class Recipient(val fullName: String, val phone: String)

@Serializable
internal data class Order(val quoteId: String, val recipient: Recipient, val from: Address, val to: Address)

@Serializable
internal data class Shipment(
    val id: String,
    val trackingNumber: String,
    val status: String,
    val expectedDeliveryDate: String,
    val recipient: Recipient,
    val from: Address,
    val to: Address,
    val quote: Quote,
)

@Serializable
internal data class Event(val status: String, val location: String, val occurredAt: String)

@Serializable
internal data class Cell(val id: String, val rack: Int, val shelf: Int, val cell: Int)

@Serializable
private data class Acceptance(val weightGrams: Int, val location: String)

@Serializable
private data class Dispatch(val location: String)

@Serializable
private data class Placement(val cellId: String)

@Serializable
private data class Pickup(val code: String)

@Serializable
private data class Delivery(val delivered: Boolean)

internal class ApiFailure(val status: Int, val details: String) : Exception()

internal class PostApi(private val engine: HttpClientEngine) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(engine) {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 20_000
        }
    }

    fun close() {
        client.close()
        engine.close()
    }

    inner class Session(private val server: String, private val userId: String) {
        private suspend inline fun <reified T> call(
            path: String,
            method: HttpMethod = HttpMethod.Get,
            body: String? = null,
            phone: String? = null,
        ): T {
            val response = client.request("$server/api/v1/$path") {
                this.method = method
                header("X-User-Id", userId)
                if (phone != null) parameter("phone", phone)
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
            val text = response.bodyAsText()
            if (!response.status.isSuccess()) throw ApiFailure(response.status.value, text)
            return json.decodeFromString<T>(text)
        }

        suspend fun quote(tariff: Tariff): Quote = call("quotes", HttpMethod.Post, json.encodeToString(tariff))

        suspend fun create(order: Order): Shipment = call("shipments", HttpMethod.Post, json.encodeToString(order))

        suspend fun find(number: String): Shipment = call("tracking/$number")

        suspend fun byPhone(phone: String): List<Shipment> = call("shipments", phone = phone)

        suspend fun timeline(number: String): List<Event> = call("tracking/$number/timeline")

        suspend fun accept(id: String, grams: Int, location: String): Shipment =
            call("shipments/$id/accept", HttpMethod.Post, json.encodeToString(Acceptance(grams, location)))

        suspend fun send(id: String, location: String): Shipment =
            call("shipments/$id/send", HttpMethod.Post, json.encodeToString(Dispatch(location)))

        suspend fun place(id: String, cell: String): Shipment =
            call("shipments/$id/storage-cell", HttpMethod.Put, json.encodeToString(Placement(cell)))

        suspend fun availableCell(postOffice: String): Cell = call("storage-cells/available/$postOffice")

        suspend fun cell(id: String): Cell = call("shipments/$id/storage-cell")

        suspend fun issue(id: String): String = call<Pickup>("shipments/$id/pickup-code", HttpMethod.Post).code

        suspend fun deliver(id: String, code: String) {
            val result = call<Delivery>("shipments/$id/deliver", HttpMethod.Post, json.encodeToString(Pickup(code)))
            if (!result.delivered) throw ApiFailure(422, "code")
        }
    }
}
