package ru.posttrack.mobile

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class PostTrackTest {
    @Test
    fun formReportsFirstInvalidFieldAndAllowsCorrection() {
        val form = Form()
        assertFalse(form.valid(destinationFields))
        assertEquals(Field.Name, form.firstInvalid)
        form[Field.Name] = "Иван Орлов"
        assertNull(form.error(Field.Name))
        assertFalse(form.valid(destinationFields))
        assertEquals(Field.Phone, form.firstInvalid)
        form[Field.Server] = "http://127.0.0.1:18080/"
        form[Field.User] = Profile.Operator.id
        assertTrue(form.valid(listOf(Field.Server, Field.User)))
        assertEquals("http://127.0.0.1:18080", form.value(Field.Server))
        form[Field.Server] = "http://127.0.0.1:18080/api/v1"
        assertFalse(form.valid(listOf(Field.Server)))
    }

    @Test
    fun trackingAndPhoneFormats() {
        val form = Form()
        form[Field.Number] = " ra123456789ru "
        form[Field.Phone] = "+7 999 000 11 22"
        assertTrue(form.valid(listOf(Field.Number, Field.Phone)))
        assertEquals("RA123456789RU", form.value(Field.Number))
        assertEquals("+79990001122", form.value(Field.Phone))
        form[Field.Phone] = "8 (999) 000-11-22"
        assertEquals("+79990001122", form.value(Field.Phone))
        form[Field.Number] = "1234 5678-901234"
        assertEquals("12345678901234", form.value(Field.Number))
        assertTrue(form.valid(listOf(Field.Number)))
        form[Field.Number] = "1234567890123"
        form[Field.Phone] = "899900011"
        assertFalse(form.valid(listOf(Field.Number, Field.Phone)))
        assertNotNull(form.error(Field.Phone))
        assertNotNull(form.error(Field.Number))
    }

    @Test
    fun parcelLimitsMatchBackend() {
        val form = Form()
        form.fillTariff()
        form[Field.Weight] = "50001"
        form[Field.Width] = "151"
        assertFalse(form.valid(tariffFields))
        form[Field.Weight] = "50000"
        form[Field.Width] = "150"
        form[Field.Length] = "150"
        assertFalse(form.valid(tariffFields))
        assertNotNull(form.error(Field.Height))
        form[Field.Length] = "140"
        assertTrue(form.valid(tariffFields))
        assertEquals("EXPRESS", form.tariff(true).serviceLevel)
    }

    @Test
    fun retryIsExplicitAndPreservesTariffForm() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var calls = 0
        val api = PostApi(MockEngine {
            calls++
            if (calls == 1) respond("{}", HttpStatusCode.ServiceUnavailable)
            else respond(quoteResponse, HttpStatusCode.Created)
        })
        try {
            val model = PostViewModel(api, "http://localhost")
            model.startTariff()
            model.form.fillTariff()
            model.calculate()
            model.awaitIdle()
            assertEquals(1, calls)
            assertNotNull(model.error)
            assertEquals("190000", model.form[Field.To])
            assertNotNull(model.retry).invoke()
            model.awaitIdle()
            assertEquals(2, calls)
            assertNull(model.retry)
            assertNull(model.error)
            assertNotNull(model.quote)
            model.order()
            model.destination()
            assertEquals(Screen.Origin, model.screen)
            assertEquals(Field.OriginRegion, model.form.firstInvalid)
        } finally {
            api.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun failedOrderPreservesInputAndDoubleTapMakesOneRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val pending = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var attempts = 0
        val engine = MockEngine {
            assertEquals(Profile.Sender.id, it.headers["X-User-Id"])
            when (it.url.encodedPath) {
                "/api/v1/quotes" -> respond(quoteResponse, HttpStatusCode.Created)
                "/api/v1/shipments" -> {
                    attempts++
                    started.complete(Unit)
                    pending.await()
                    respond("{}", HttpStatusCode.BadGateway)
                }
                else -> fail("Unexpected request")
            }
        }
        val api = PostApi(engine)
        try {
            val model = PostViewModel(api, "http://localhost")
            model.startTariff()
            model.form.fillTariff()
            model.calculate()
            model.awaitIdle()
            assertEquals("120,05 ₽", model.quote?.price())
            model.order()
            orderFields.forEach { model.edit(it, "Тест") }
            model.destination()
            model.edit(Field.Phone, "+79990001122")
            model.ask(Action.Create)
            assertNotNull(model.confirmation)
            model.dismiss()
            assertEquals(0, attempts)
            model.ask(Action.Create)
            model.confirm()
            model.confirm()
            started.await()
            model.ask(Action.Create)
            model.confirm()
            assertNotNull(model.busy)
            pending.complete(Unit)
            model.awaitIdle()
            assertEquals(1, attempts)
            assertEquals(Screen.Order, model.screen)
            assertEquals("+79990001122", model.form[Field.Phone])
            assertNotNull(model.error)
            assertNull(model.retry)
            assertNull(model.shipment)
            model.back()
            model.back()
            model.edit(Field.Weight, "1200")
            assertNull(model.quote)
        } finally {
            pending.complete(Unit)
            api.close()
            Dispatchers.resetMain()
        }
    }

    private suspend fun PostViewModel.awaitIdle() = withTimeout(60_000) {
        while (busy != null) delay(10)
    }

    private fun Form.fillTariff() {
        this[Field.From] = "101000"
        this[Field.To] = "190000"
        this[Field.Weight] = "1000"
        dimensions.forEach { this[it] = "10" }
    }

    private val quoteResponse = """
        {"id":"quote","priceMinor":12005,"currency":"RUB","deliveryFrom":"2026-12-19","deliveryTo":"2026-12-21",
        "parcel":{"weightGrams":1000,"lengthCm":10,"widthCm":10,"heightCm":10},"ignored":"field"}
    """.trimIndent()
}
