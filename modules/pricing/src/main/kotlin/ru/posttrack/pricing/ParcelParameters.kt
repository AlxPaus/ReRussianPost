package ru.posttrack.pricing

import ru.posttrack.shared.InvalidValue

@JvmInline
value class WeightGrams(
    val value: Int,
) {
    init {
        if (value <= 0) throw InvalidValue("weightGrams", "must be greater than zero")
        if (value > MAX_PARCEL_WEIGHT_GRAMS) {
            throw InvalidValue("weightGrams", "must not exceed $MAX_PARCEL_WEIGHT_GRAMS")
        }
    }

    companion object {
        const val MAX_PARCEL_WEIGHT_GRAMS = 50_000
    }
}

data class DimensionsCm(
    val length: Int,
    val width: Int,
    val height: Int,
) {
    init {
        listOf("length" to length, "width" to width, "height" to height).forEach { (name, value) ->
            if (value <= 0) throw InvalidValue(name, "must be greater than zero")
            if (value > MAX_DIMENSION_CM) throw InvalidValue(name, "must not exceed $MAX_DIMENSION_CM cm")
        }
        if (length + width + height > MAX_DIMENSIONS_SUM_CM) {
            throw InvalidValue("dimensions", "sum must not exceed $MAX_DIMENSIONS_SUM_CM cm")
        }
    }

    companion object {
        const val MAX_DIMENSION_CM = 150
        const val MAX_DIMENSIONS_SUM_CM = 300
    }
}

data class ParcelParameters(
    val weight: WeightGrams,
    val dimensions: DimensionsCm,
)
