package ru.posttrack.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException

internal enum class Screen(val title: String) {
    Home("PostTrack"), Settings("Подключение"), Tariff("Стоимость доставки"),
    Origin("Откуда отправляем"), Order("Получатель"), Details("Отправление"),
}

internal enum class Action(val title: String, val progress: String, val warning: String) {
    Create("Оформить отправление", "Оформляем отправление", "Заказ будет передан в Почту России. Отменить его в приложении нельзя."),
    Accept("Принять посылку", "Регистрируем приём", "Подтвердите вес и приём в отделении."),
    Send("Отправить в путь", "Обновляем статус", "Посылка будет отмечена как отправленная."),
    Place("Разместить в ячейке", "Занимаем ячейку", "Посылка будет готова к выдаче."),
    Issue("Получить код", "Запрашиваем код", "Предыдущий код перестанет действовать."),
    Deliver("Выдать посылку", "Проверяем код", "Выдача завершит доставку и освободит ячейку."),
}

internal class PostViewModel(private val api: PostApi, initialServer: String) : ViewModel() {
    val form = Form()
    var screen by mutableStateOf(Screen.Home)
        private set
    var profile by mutableStateOf(Profile.Sender)
        private set
    var selected by mutableStateOf(profile)
        private set
    private var server = initialServer
    private var userId = profile.id
    var express by mutableStateOf(false)
        private set
    var searchByPhone by mutableStateOf(false)
        private set
    var results by mutableStateOf<List<Shipment>?>(null)
        private set
    var quote by mutableStateOf<Quote?>(null)
        private set
    var shipment by mutableStateOf<Shipment?>(null)
        private set
    var timeline by mutableStateOf<List<Event>?>(null)
        private set
    var cell by mutableStateOf<Cell?>(null)
        private set
    var pickup by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var retry by mutableStateOf<(() -> Unit)?>(null)
        private set
    var confirmation by mutableStateOf<Action?>(null)
        private set

    override fun onCleared() = api.close()

    fun back() {
        if (busy != null) return
        if (confirmation != null) {
            dismiss()
            return
        }
        if (screen == Screen.Details) {
            pickup = null
            shipment = null
            form.clear(listOf(Field.Code, Field.Actual, Field.Location))
        }
        val previous = when (screen) {
            Screen.Order -> Screen.Origin
            Screen.Origin -> Screen.Tariff
            else -> Screen.Home
        }
        move(previous)
    }

    private fun move(target: Screen) {
        screen = target
        notice = null
        error = null
        retry = null
    }

    fun settings() {
        selected = profile
        form[Field.Server] = server
        form[Field.User] = userId
        move(Screen.Settings)
    }

    fun select(value: Profile) {
        selected = value
        form[Field.User] = value.id
    }

    fun saveSettings() {
        if (!form.valid(listOf(Field.Server, Field.User))) return
        val newServer = form.value(Field.Server)
        if (newServer != server || form.value(Field.User) != userId || profile != selected) {
            form.clear(orderFields + tariffFields + Field.SearchPhone)
            if (server != newServer) form[Field.Number] = ""
            quote = null
            results = null
            searchByPhone = false
            profile = selected
            server = newServer
            userId = form.value(Field.User)
        }
        move(Screen.Home)
    }

    fun edit(field: Field, value: String) {
        if (busy != null) return
        form[field] = value
        if (field in tariffFields) quote = null
        if (field == Field.SearchPhone) results = null
        error = null
        retry = null
    }

    fun usePhone(value: Boolean) {
        searchByPhone = value
        results = null
        error = null
        retry = null
    }

    fun search() {
        val field = if (searchByPhone) Field.SearchPhone else Field.Number
        if (!form.valid(listOf(field))) return
        request("Ищем отправления") {
            if (searchByPhone) results = byPhone(form.value(field)) else show(find(form.value(field)))
        }
    }

    fun open(number: String) = request("Загружаем отправление") { show(find(number)) }

    fun history() = request("Загружаем историю") {
        timeline = this.timeline(requireNotNull(shipment).trackingNumber)
    }

    fun locate() = request("Ищем ячейку") {
        cell = cell(requireNotNull(shipment).id)
    }

    fun suggestCell() = request("Проверяем свободные ячейки") {
        cell = availableCell(requireNotNull(shipment).to.postalCode)
    }

    fun startTariff() = move(Screen.Tariff)

    fun setService(value: Boolean) {
        if (value != express) quote = null
        express = value
        error = null
        retry = null
    }

    fun calculate() {
        if (!form.valid(tariffFields)) return
        quote = null
        request("Рассчитываем стоимость") { quote = quote(form.tariff(express)) }
    }

    fun order() {
        if (quote != null) move(Screen.Origin)
    }

    fun destination() {
        if (form.valid(originFields)) move(Screen.Order)
    }

    private fun show(item: Shipment, message: String? = null) {
        if (shipment?.id != item.id || shipment?.status != item.status) {
            pickup = null
            form.clear(listOf(Field.Code, Field.Actual, Field.Location))
        }
        form[Field.Number] = item.trackingNumber
        shipment = item
        results = results?.map { if (it.id == item.id) item else it }
        timeline = null
        cell = null
        move(Screen.Details)
        notice = message
    }

    fun ask(action: Action) {
        if (busy != null) return
        val fields = when (action) {
            Action.Create -> destinationFields
            Action.Accept -> listOf(Field.Actual, Field.Location)
            Action.Send -> listOf(Field.Location)
            Action.Place -> if (cell == null) return else emptyList()
            Action.Issue -> emptyList()
            Action.Deliver -> listOf(Field.Code)
        }
        if (form.valid(fields)) confirmation = action
    }

    fun dismiss() {
        confirmation = null
    }

    fun confirm() {
        val action = confirmation ?: return
        dismiss()
        request(action.progress, action) {
            val item = shipment
            when (action) {
                Action.Create -> {
                    val created = create(form.order(requireNotNull(quote).id))
                    form.clear(tariffFields + orderFields)
                    quote = null
                    show(created, "Отправление оформлено. Сохраните трек-номер.")
                }
                Action.Accept -> show(
                    accept(requireNotNull(item).id, form.value(Field.Actual).toInt(), form.value(Field.Location)),
                    "Приём подтверждён",
                )
                Action.Send -> show(send(requireNotNull(item).id, form.value(Field.Location)), "Посылка отправлена")
                Action.Place -> show(place(requireNotNull(item).id, requireNotNull(cell).id), "Ячейка занята")
                Action.Issue -> {
                    pickup = null
                    form[Field.Code] = ""
                    pickup = issue(requireNotNull(item).id)
                }
                Action.Deliver -> {
                    deliver(requireNotNull(item).id, form.value(Field.Code))
                    show(item.copy(status = "DELIVERED"), "Выдача подтверждена")
                }
            }
        }
    }

    private fun request(label: String, action: Action? = null, block: suspend PostApi.Session.() -> Unit) {
        if (busy != null) return
        busy = label
        error = null
        retry = null
        notice = null
        viewModelScope.launch {
            try {
                api.Session(server, userId).block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.messageForUser(action)
                if (action == Action.Place) cell = null
                if (action == null && (failure !is ApiFailure || failure.status >= 500)) {
                    retry = { request(label, block = block) }
                }
            } finally {
                busy = null
            }
        }
    }
}

private fun Exception.messageForUser(action: Action?): String {
    if (this is ApiFailure) {
        when (status) {
            403 -> return "Нет доступа. Проверьте профиль и ID пользователя в настройках."
            404 -> return when {
                "Quote" in details -> "Расчёт не найден. Вернитесь и пересчитайте стоимость."
                "Available storage cell" in details -> "Свободных ячеек нет. Проверьте ещё раз после выдачи посылок."
                "Storage cell" in details -> "Ячейка не найдена. Обновите отправление."
                "Pickup code" in details -> "Получите код выдачи и попробуйте снова."
                else -> "Отправление не найдено. Проверьте трек-номер."
            }
            409 -> return "Данные уже существуют. Проверьте отправление перед новой попыткой."
            400, 422 -> return when {
                "expired" in details -> "Срок расчёта истёк. Вернитесь и пересчитайте стоимость."
                "Actual weight" in details -> "Вес отличается от заявленного. Проверьте вес посылки."
                "Invalid transition" in details -> "Статус изменился. Обновите отправление."
                action == Action.Deliver -> "Код неверный или устарел. Проверьте его или получите новый."
                action == Action.Place -> "Ячейка уже недоступна. Обновите статус и подберите другую."
                action == Action.Create -> "Проверьте адрес и данные получателя. Почта отклонила заказ."
                else -> "Проверьте введённые данные. Сервер отклонил запрос."
            }
        }
    }
    val message = when (this) {
        is HttpRequestTimeoutException -> "Время ожидания истекло."
        is ApiFailure -> "Сервис временно недоступен."
        is SerializationException -> "Ответ сервера не удалось прочитать."
        else -> "Нет связи с сервером. Проверьте сеть и адрес."
    }
    return message + when (action) {
        null -> " Попробуйте ещё раз."
        Action.Create -> " Результат неизвестен. Перед повтором уточните у оператора, создан ли заказ."
        else -> " Обновите отправление перед повтором."
    }
}
