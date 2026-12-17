package ru.posttrack.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import io.ktor.http.Url

internal enum class Profile(val title: String, val id: String) {
    Sender("Отправитель", "00000000-0000-4000-8000-000000000001"),
    Operator("Оператор", "00000000-0000-4000-8000-000000000002"),
    Courier("Курьер", "00000000-0000-4000-8000-000000000003"),
}

internal enum class Field(val label: String) {
    Server("Адрес сервера"),
    User("ID пользователя"),
    Number("Трек-номер"),
    SearchPhone("Телефон получателя"),
    From("Индекс отправителя"),
    To("Индекс получателя"),
    Weight("Вес, г"),
    Length("Длина, см"),
    Width("Ширина, см"),
    Height("Высота, см"),
    Name("ФИО получателя"),
    Phone("Телефон получателя"),
    OriginRegion("Регион отправителя"),
    OriginCity("Город отправителя"),
    OriginAddress("Улица, дом, квартира"),
    Region("Регион получателя"),
    City("Город получателя"),
    Street("Улица"),
    House("Дом"),
    Room("Квартира, если есть"),
    Actual("Фактический вес, г"),
    Location("Отделение или город"),
    Code("Код из 6 цифр"),
}

internal val dimensions = listOf(Field.Length, Field.Width, Field.Height)
internal val tariffFields = listOf(Field.From, Field.To, Field.Weight) + dimensions
internal val originFields = listOf(Field.OriginRegion, Field.OriginCity, Field.OriginAddress)
internal val destinationFields = listOf(
    Field.Name, Field.Phone,
    Field.Region, Field.City, Field.Street, Field.House, Field.Room,
)

internal val orderFields = originFields + destinationFields

internal class Form {
    private val values = mutableStateMapOf<Field, String>()
    private val errors = mutableStateMapOf<Field, String>()
    var validationAttempt by mutableIntStateOf(0)
        private set
    var firstInvalid: Field? = null
        private set
    private val uuid = Regex("[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}")

    operator fun get(field: Field) = values[field].orEmpty()

    operator fun set(field: Field, value: String) {
        values[field] = value
        errors.remove(field)
        if (field in dimensions && errors[Field.Height] == TOTAL_SIZE_ERROR) errors.remove(Field.Height)
        if (field in listOf(Field.Street, Field.House, Field.Room) && errors[Field.House] == ADDRESS_ERROR) {
            errors.remove(Field.House)
        }
    }

    fun error(field: Field) = errors[field]

    fun clear(fields: List<Field>) = fields.forEach { this[it] = "" }

    fun value(field: Field): String {
        val raw = this[field].trim()
        return when (field) {
            Field.Number -> raw.uppercase().filterNot { it.isWhitespace() || it == '-' }
            Field.Phone, Field.SearchPhone -> {
                val digits = raw.filterNot { it.isWhitespace() || it in "()-" }
                when {
                    digits.length == 11 && digits.first() in "78" -> "+7" + digits.drop(1)
                    else -> digits
                }
            }
            Field.Server -> raw.trimEnd('/')
            else -> raw
        }
    }

    private fun problem(field: Field): String? {
        val text = value(field)
        if (text.isBlank() && field != Field.Room) return "Заполните поле"
        return when (field) {
            Field.Server -> {
                val url = runCatching { Url(text) }.getOrNull()
                if (url == null || !Regex("https?://[^\\s/?#@]+").matches(text) || url.host.isBlank()) {
                    "Введите адрес с http:// или https:// без пути"
                } else null
            }
            Field.User -> if (!uuid.matches(text)) "Нужен UUID из 36 символов" else null
            Field.Number -> if (!text.matches(Regex("[0-9]{14}|[A-Z]{2}[0-9]{9}[A-Z]{2}"))) {
                "Введите 14 цифр или номер вида RA123456789RU"
            } else null
            Field.From, Field.To, Field.Code -> if (!text.matches(Regex("[0-9]{6}"))) "Введите 6 цифр" else null
            Field.Phone, Field.SearchPhone -> if (!text.matches(Regex("\\+[1-9][0-9]{7,14}"))) {
                "Введите номер с кодом страны, например +79990001122"
            } else null
            Field.Weight, Field.Actual -> if (text.toIntOrNull() !in 1..50000) "От 1 до 50 000 г" else null
            Field.Length, Field.Width, Field.Height -> if (text.toIntOrNull() !in 1..150) "От 1 до 150 см" else null
            Field.Name -> if (text.length > 200) "Не больше 200 символов" else null
            else -> if (text.length > 255) "Не больше 255 символов" else null
        }
    }

    fun valid(fields: List<Field>): Boolean {
        errors.clear()
        fields.forEach { field -> problem(field)?.let { errors[field] = it } }
        if (Field.Height in fields && dimensions.none { it in errors } && dimensions.sumOf { value(it).toInt() } > 300) {
            errors[Field.Height] = TOTAL_SIZE_ERROR
        }
        if (Field.House in fields && destinationLine().length > 255) {
            errors[Field.House] = ADDRESS_ERROR
        }
        firstInvalid = fields.firstOrNull { it in errors }
        validationAttempt++
        return errors.isEmpty()
    }

    fun tariff(express: Boolean) = Tariff(
        value(Field.From), value(Field.To),
        Parcel(value(Field.Weight).toInt(), value(Field.Length).toInt(), value(Field.Width).toInt(), value(Field.Height).toInt()),
        if (express) "EXPRESS" else "STANDARD",
    )

    private fun destinationLine() = listOfNotNull(
        value(Field.Street), value(Field.House), value(Field.Room).ifBlank { null },
    ).joinToString(", ")

    fun order(quoteId: String) = Order(
        quoteId,
        Recipient(value(Field.Name), value(Field.Phone)),
        Address(value(Field.From), value(Field.OriginRegion), value(Field.OriginCity), value(Field.OriginAddress)),
        Address(
            value(Field.To), value(Field.Region), value(Field.City), destinationLine(),
            value(Field.Street), value(Field.House), value(Field.Room).ifBlank { null },
        ),
    )

    private companion object {
        const val TOTAL_SIZE_ERROR = "Сумма трёх размеров не должна превышать 300 см"
        const val ADDRESS_ERROR = "Сократите адрес до 255 символов"
    }
}
