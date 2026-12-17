package ru.posttrack.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun PostViewModel.Home() {
    Panel(Ink) {
        Text(profile.title, color = Mint, fontWeight = FontWeight.SemiBold)
        Heading("Где посылка?", Color.White)
        if (!LocalCompact.current) Text(
            when (profile) {
                Profile.Sender -> "Узнайте статус и дату доставки своего отправления."
                Profile.Operator -> "Найдите посылку для приёма, хранения или выдачи."
                Profile.Courier -> "Откройте принятую посылку, чтобы отправить её в путь."
            },
            color = Sky,
        )
    }
    Panel {
        if (profile == Profile.Operator) {
            Choices("По треку", "По телефону", searchByPhone, ::usePhone)
        }
        Input(if (searchByPhone) Field.SearchPhone else Field.Number)
        if (!searchByPhone) Hint("14 цифр или номер вида RA123456789RU")
        Primary(if (searchByPhone) "Найти отправления" else "Отследить", ::search)
    }
    results?.let { items ->
        if (items.isEmpty()) {
            Panel { Hint("По этому телефону отправлений нет. Проверьте номер.") }
        }
        val firstResult = remember { BringIntoViewRequester() }
        LaunchedEffect(items) {
            if (items.isNotEmpty()) {
                withFrameNanos { }
                firstResult.bringIntoView()
            }
        }
        items.forEachIndexed { index, item ->
            Panel(modifier = if (index == 0) Modifier.bringIntoViewRequester(firstResult) else Modifier) {
                Heading(item.trackingNumber)
                Hint("${status(item.status)} · ${item.to.city}")
                Secondary("Открыть") { open(item.trackingNumber) }
            }
        }
    }
    if (profile == Profile.Sender) {
        val draft = (tariffFields + orderFields).any { form[it].isNotBlank() }
        if (LocalCompact.current) {
            StartButton(draft)
        } else {
            Panel {
                Heading(if (draft) "Черновик отправления" else "Отправить посылку")
                Hint("Укажите индексы, вес и размеры. Сначала покажем цену и сроки.")
                StartButton(draft)
            }
        }
    }
}

@Composable
private fun PostViewModel.StartButton(draft: Boolean) {
    FilledTonalButton(onClick = ::startTariff, modifier = buttonSize, enabled = busy == null, shape = buttonShape) {
        Text(if (draft) "Продолжить оформление" else "Рассчитать доставку")
    }
}

@Composable
private fun PostViewModel.Choices(first: String, second: String, selected: Boolean, change: (Boolean) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(first, second).forEachIndexed { index, text ->
            FilterChip(
                selected = selected == (index == 1), onClick = { change(index == 1) },
                label = { Text(text) }, enabled = busy == null,
            )
        }
    }
}

@Composable
internal fun PostViewModel.Settings() {
    Panel {
        Heading("Профиль")
        Hint("Выберите, от чьего имени выполнять действия.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Profile.entries.forEach { role ->
                FilterChip(selected == role, { select(role) }, { Text(role.title) })
            }
        }
        Hint(when (selected) {
            Profile.Sender -> "Расчёт, оформление и отслеживание своих отправлений."
            Profile.Operator -> "Поиск по телефону, приём, хранение и выдача."
            Profile.Courier -> "Передача принятых посылок в доставку."
        })
    }
    Panel {
        var expanded by remember { mutableStateOf(false) }
        Heading("Сервер")
        Hint(form[Field.Server])
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Свернуть" else "Изменить подключение")
        }
        if (expanded || form.error(Field.User) != null || form.error(Field.Server) != null) {
            Input(Field.Server)
            Input(Field.User)
            Hint("Укажите адрес без /api/v1 и ID пользователя с выбранной ролью.")
        }
        if ((tariffFields + orderFields).any { form[it].isNotBlank() }) {
            Hint("Смена профиля или сервера очистит черновик оформления.")
        }
    }
}

@Composable
internal fun PostViewModel.TariffScreen() {
    Panel {
        Hint("Шаг 1 из 3")
        Heading("Маршрут")
        Input(Field.From)
        Input(Field.To)
        Choices("Обычная", "Экспресс", express, ::setService)
    }
    Panel {
        Heading("Посылка")
        Input(Field.Weight)
        Hint("Каждая сторона до 150 см, в сумме до 300 см.")
        dimensions.forEach { Input(it) }
    }
    quote?.let {
        Panel(Sky) {
            Heading(it.price())
            Text("Доставка ${it.period()}")
            Hint("Расчёт действует 30 минут.")
            Secondary("Пересчитать", ::calculate)
        }
    }
}

@Composable
internal fun PostViewModel.Footer() {
    if (screen == Screen.Home || screen == Screen.Details) return
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        when (screen) {
            Screen.Tariff -> if (quote == null) {
                Primary("Узнать стоимость", ::calculate)
            } else {
                Primary("Далее · ${quote?.price()}", ::order)
            }
            Screen.Origin -> Primary("К получателю", ::destination)
            Screen.Order -> Primary("Проверить отправление") { ask(Action.Create) }
            Screen.Settings -> Primary("Применить", ::saveSettings)
            else -> Unit
        }
    }
}

@Composable
internal fun PostViewModel.OriginScreen() {
    Panel(Ink) {
        Text("Шаг 2 из 3  ·  ${form[Field.From]} → ${form[Field.To]}", color = Mint)
        Heading(requireNotNull(quote).price(), Color.White)
    }
    Panel {
        Heading("Адрес отправителя")
        originFields.forEach { Input(it) }
        Hint("Если город сам является регионом, укажите его в обоих полях.")
    }
}

@Composable
internal fun PostViewModel.OrderScreen() {
    Panel {
        Hint("Шаг 3 из 3")
        Heading("Кому отправляем")
        Input(Field.Name)
        Input(Field.Phone)
        Hint("Например, +7 999 000-11-22")
    }
    Panel {
        Heading("Куда · ${form[Field.To]}")
        destinationFields.drop(2).forEach { Input(it) }
    }
}

internal fun PostViewModel.summary(action: Action): String {
    if (action == Action.Create) {
        val order = form.order(requireNotNull(quote).id)
        return listOf(
            "${order.recipient.fullName} · ${order.recipient.phone}",
            "Откуда: ${order.from.postalCode}, ${order.from.city}, ${order.from.addressLine}",
            "Куда: ${order.to.postalCode}, ${order.to.city}, ${order.to.addressLine}",
            "${form[Field.Weight]} г · ${quote?.price()}",
        ).joinToString("\n")
    }
    val item = requireNotNull(shipment)
    val context = when (action) {
        Action.Accept -> "${form[Field.Actual]} г · ${form[Field.Location]}"
        Action.Send -> form[Field.Location]
        Action.Place -> requireNotNull(cell).label()
        else -> item.recipient.fullName
    }
    return "${item.trackingNumber}\n$context"
}

private fun Cell.label() = "Стеллаж $rack · полка $shelf · ячейка $cell"

@Composable
private fun PostViewModel.Submit(action: Action) = Primary(action.title) { ask(action) }

@Composable
internal fun PostViewModel.Details(item: Shipment) {
    Panel(Ink) {
        Text(status(item.status), color = Mint, fontWeight = FontWeight.Bold)
        TrackNumber(item.trackingNumber)
        Text("${item.from.city}  →  ${item.to.city}", color = Color.White)
        if (item.status !in listOf("DELIVERED", "READY_FOR_PICKUP")) {
            Text("Ожидаемая дата · ${date(item.expectedDeliveryDate)}", color = Sky)
        }
    }
    Panel {
        Text(item.recipient.fullName, fontWeight = FontWeight.Bold)
        Hint("${item.to.postalCode}, ${item.to.city}, ${item.to.addressLine}")
        Hint("Заявлено ${item.quote.parcel.weightGrams} г · ${item.quote.price()}")
        Secondary("Обновить статус") { open(item.trackingNumber) }
    }
    when {
        profile == Profile.Operator && item.status == "CREATED" -> Panel {
            Heading("Приём в отделении")
            Input(Field.Actual)
            Input(Field.Location)
            Submit(Action.Accept)
        }
        profile == Profile.Courier && item.status == "ACCEPTED" -> Panel {
            Heading("Передача в доставку")
            Input(Field.Location)
            Submit(Action.Send)
        }
        profile == Profile.Operator && item.status == "IN_TRANSIT" -> Panel {
            Heading("Хранение · ${item.to.postalCode}")
            val available = cell
            if (available == null) {
                Hint("Подберём свободное место в отделении получателя.")
                Primary("Подобрать ячейку", ::suggestCell)
            } else {
                Text(available.label())
                Submit(Action.Place)
            }
        }
        profile == Profile.Operator && item.status == "READY_FOR_PICKUP" -> Panel {
            Heading("Выдача")
            Secondary("Найти ячейку", ::locate)
            cell?.let { Text(it.label()) }
            Secondary(if (pickup == null) "Получить код" else "Получить новый код") { ask(Action.Issue) }
            pickup?.let { Heading("Код на 15 минут · $it") }
            Input(Field.Code)
            Submit(Action.Deliver)
        }
    }
    Panel {
        Heading("История движения")
        timeline?.let { events ->
            if (events.isEmpty()) Hint("События ещё не поступили. Обновите историю позже.")
            events.asReversed().forEach {
                HorizontalDivider()
                Text(status(it.status), fontWeight = FontWeight.SemiBold)
                Hint("${it.location} · ${date(it.occurredAt.take(10))} ${it.occurredAt.drop(11).take(5)} UTC")
            }
        }
        Secondary(if (timeline == null) "Показать историю" else "Обновить историю", ::history)
    }
}

@Suppress("DEPRECATION")
@Composable
private fun TrackNumber(number: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(number) { mutableStateOf(false) }
    SelectionContainer { Heading(number, Color.White) }
    TextButton(
        onClick = {
            clipboard.setText(AnnotatedString(number))
            copied = true
        },
        colors = ButtonDefaults.textButtonColors(contentColor = Mint),
        contentPadding = PaddingValues(horizontal = 0.dp),
    ) { Text(if (copied) "Номер скопирован" else "Скопировать трек-номер") }
}

internal fun Quote.price(): String {
    val minor = priceMinor % 100
    val fraction = if (minor == 0L) "" else "," + minor.toString().padStart(2, '0')
    return "${priceMinor / 100}$fraction ${if (currency == "RUB") "₽" else currency}"
}

private fun Quote.period() = listOf(deliveryFrom, deliveryTo).distinct().joinToString(" – ", transform = ::date)

private fun date(iso: String) = iso.split("-").reversed().joinToString(".")

private fun status(value: String) = when (value) {
    "CREATED" -> "Оформлено"
    "ACCEPTED" -> "Принято в отделении"
    "IN_TRANSIT" -> "В пути"
    "READY_FOR_PICKUP" -> "Готово к выдаче"
    "DELIVERED" -> "Выдано"
    else -> value
}
