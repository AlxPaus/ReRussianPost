package ru.posttrack.app.infrastructure.russianpost

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.posttrack.pricing.DeliveryQuoteProvider
import ru.posttrack.pricing.QuoteCalculation
import ru.posttrack.pricing.QuoteRequest
import ru.posttrack.pricing.ServiceLevel
import ru.posttrack.pricing.Money
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Clock
import java.time.Duration
import java.time.LocalDate

class RussianPostQuoteProvider(
    private val client: HttpClient,
    private val token: String?,
    private val userKey: String?,
    private val clock: Clock,
) : DeliveryQuoteProvider {
    override fun calculate(request: QuoteRequest): QuoteCalculation {
        if (token.isNullOrBlank() || userKey.isNullOrBlank()) throw QuoteProviderUnavailable()
        val product = if (request.serviceLevel == ServiceLevel.STANDARD) "POSTAL_PARCEL" else "EMS"
        val dimensions = request.parcel.dimensions
        val body =
            JSON.encodeToString(
                TariffRequest(
                    request.from.value,
                    request.to.value,
                    product,
                    request.parcel.weight.value,
                    TariffDimensions(dimensions.length, dimensions.width, dimensions.height),
                ),
            )
        val httpRequest =
            HttpRequest
                .newBuilder(URI.create(TARIFF_URL))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "AccessToken $token")
                .header("X-User-Authorization", "Basic $userKey")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
        val response = send(httpRequest)
        if (response.statusCode() == 400 || response.statusCode() == 422) {
            throw IllegalArgumentException("Russian Post rejected the route or parcel parameters")
        }
        if (response.statusCode() !in 200..299) throw QuoteProviderFailure()
        return parse(response.body(), product)
    }

    private fun send(request: HttpRequest): HttpResponse<String> =
        try {
            client.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw QuoteProviderFailure(error)
        } catch (error: Exception) {
            throw QuoteProviderFailure(error)
        }

    private fun parse(
        body: String,
        product: String,
    ): QuoteCalculation =
        try {
            val tariff = JSON.decodeFromString<TariffResponse>(body)
            val delivery = requireNotNull(tariff.deliveryTime) { "Missing delivery period" }
            val minDays = delivery.minDays ?: delivery.maxDays
            require(minDays >= 0 && delivery.maxDays >= minDays)
            require(tariff.totalRate >= 0 && tariff.totalVat >= 0)
            val today = LocalDate.now(clock)
            QuoteCalculation(
                price = Money(Math.addExact(tariff.totalRate, tariff.totalVat)),
                deliveryFrom = today.plusDays(minDays.toLong()),
                deliveryTo = today.plusDays(delivery.maxDays.toLong()),
                provider = "RUSSIAN_POST",
                productCode = product,
            )
        } catch (error: Exception) {
            throw QuoteProviderFailure(error)
        }

    companion object {
        private const val TARIFF_URL = "https://otpravka-api.pochta.ru/1.0/tariff"
        private val JSON =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
    }
}
