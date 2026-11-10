package ru.posttrack.app.infrastructure.russianpost

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class TariffRequest(
    @SerialName("index-from") val from: String,
    @SerialName("index-to") val to: String,
    @SerialName("mail-type") val mailType: String,
    val mass: Int,
    val dimension: TariffDimensions,
    @SerialName("mail-category") val mailCategory: String = "ORDINARY",
)

@Serializable
internal data class TariffDimensions(
    val length: Int,
    val width: Int,
    val height: Int,
)

@Serializable
internal data class TariffResponse(
    @SerialName("total-rate") val totalRate: Long,
    @SerialName("total-vat") val totalVat: Long,
    @SerialName("delivery-time") val deliveryTime: DeliveryTime? = null,
)

@Serializable
internal data class DeliveryTime(
    @SerialName("max-days") val maxDays: Int,
    @SerialName("min-days") val minDays: Int? = null,
)
