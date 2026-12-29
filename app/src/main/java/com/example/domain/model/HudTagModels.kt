package com.example.domain.model

enum class NormalizedUnit(val displaySuffix: String, val dbKey: String) {
    KG("/kg", "kg"),
    LITER("/L", "l"),
    UNIT("/un", "un");

    companion object {
        fun fromRaw(rawUnit: String): NormalizedUnit = when (rawUnit.trim().lowercase()) {
            "g", "gr", "gramas", "kg", "quilo" -> KG
            "ml", "l", "lt", "litro", "litros" -> LITER
            else -> UNIT
        }
    }
}

enum class ShelfVerdict {
    BEST_VALUE,
    AVERAGE,
    TRAP_OR_EXPENSIVE,
    NEEDS_CONFIRMATION
}

enum class HudScanMode {
    SHELF_HUD,
    NFCE_QR,
    QUICK_CART
}

data class NormalizedBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun centerX(): Float = (left + right) * 0.5f
    fun centerY(): Float = (top + bottom) * 0.5f
    fun width(): Float = (right - left).coerceAtLeast(0f)
    fun height(): Float = (bottom - top).coerceAtLeast(0f)
}

data class UnitPriceResult(
    val standardUnit: NormalizedUnit,
    val standardQuantity: Double,
    val regularUnitPrice: Double,
    val effectivePrice: Double,
    val effectiveUnitPrice: Double,
    val discountPercent: Double,
    val isFakePromo: Boolean
)

data class HistoricalDelta(
    val medianUnitPrice: Double?,
    val deltaPercentVsLast: Double?,
    val deltaLabel: String?,
    val isThirtyDayLow: Boolean
)

data class EvaluatedShelfItem(
    val trackingId: String,
    val rawText: String,
    val parsed: ParsedLabelDto,
    val unitPriceResult: UnitPriceResult,
    val verdict: ShelfVerdict,
    val verdictReason: String,
    val needsConfirmation: Boolean,
    val forbiddenHits: List<String>,
    val historicalDelta: HistoricalDelta?,
    val bounds: NormalizedBounds,
    val savedRecordId: Long? = null
)

data class CartItem(
    val id: String,
    val productName: String,
    val brand: String?,
    val unitPriceFormatted: String,
    val unitPriceValue: Double,
    val effectivePrice: Double,
    val quantity: Int = 1,
    val verdict: ShelfVerdict
)
