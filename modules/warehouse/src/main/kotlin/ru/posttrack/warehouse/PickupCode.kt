package ru.posttrack.warehouse

import ru.posttrack.shipment.Shipment
import ru.posttrack.shipment.ShipmentId
import ru.posttrack.shipment.ShipmentStatus
import java.time.Instant

class PickupCode private constructor(
    val shipmentId: ShipmentId,
    val hash: String,
    val issuedAt: Instant,
    val expiresAt: Instant,
    attemptsLeft: Int = 5,
    usedAt: Instant? = null,
) {
    var attemptsLeft: Int = attemptsLeft
        private set

    var usedAt: Instant? = usedAt
        private set

    init {
        require(hash.isNotBlank() && hash.length <= 255) { "Invalid pickup code hash" }
        require(expiresAt.isAfter(issuedAt)) { "Pickup code expiration must follow its issue time" }
        require(attemptsLeft in 0..5) { "Pickup code attempts must be between 0 and 5" }
        require(usedAt == null || (!usedAt.isBefore(issuedAt) && usedAt.isBefore(expiresAt))) {
            "Pickup code must be used between issue and expiration"
        }
    }

    fun verify(
        code: String,
        hasher: PickupCodeHasher,
        at: Instant,
    ): Boolean {
        if (usedAt != null || at.isBefore(issuedAt) || !at.isBefore(expiresAt) || attemptsLeft == 0) return false
        if (!hasher.matches(code, hash)) {
            attemptsLeft--
            return false
        }
        usedAt = at
        return true
    }

    companion object {
        private val CODE_PATTERN = Regex("\\d{6}")

        fun issue(
            shipment: Shipment,
            generator: PickupCodeGenerator,
            hasher: PickupCodeHasher,
            issuedAt: Instant,
            expiresAt: Instant,
        ): IssuedPickupCode {
            require(shipment.status == ShipmentStatus.READY_FOR_PICKUP) { "Shipment is not ready for pickup" }
            val code = generator.generate().trim()
            require(code.matches(CODE_PATTERN)) { "Pickup code must contain exactly 6 digits" }
            val pickupCode =
                PickupCode(
                    shipmentId = shipment.id,
                    hash = hasher.hash(code),
                    issuedAt = issuedAt,
                    expiresAt = expiresAt,
                    attemptsLeft = 5,
                    usedAt = null,
                )
            return IssuedPickupCode(code, pickupCode)
        }

        fun restore(
            shipmentId: ShipmentId,
            hash: String,
            issuedAt: Instant,
            expiresAt: Instant,
            attemptsLeft: Int,
            usedAt: Instant?,
        ): PickupCode = PickupCode(shipmentId, hash, issuedAt, expiresAt, attemptsLeft, usedAt)
    }
}

data class IssuedPickupCode(
    val code: String,
    val pickupCode: PickupCode,
)
