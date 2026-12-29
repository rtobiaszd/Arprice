package com.example.domain.calculator

import com.example.domain.model.NormalizedUnit
import com.example.domain.model.ParsedLabelDto
import com.example.domain.model.UnitPriceResult
import kotlin.math.roundToLong

/**
 * 100% deterministic Kotlin math engine.
 * Rule Zero AI Hallucination: AI/SLM never computes unit prices, conversions, or discounts.
 */
object UnitPriceCalculator {

    private const val FAKE_PROMO_THRESHOLD_PERCENT = 3.0

    fun calculate(parsed: ParsedLabelDto): UnitPriceResult {
        val standardUnit = NormalizedUnit.fromRaw(parsed.unit)
        val safeQty = if (parsed.netQuantity > 0.0) parsed.netQuantity else 1.0

        val standardQuantity = when (parsed.unit.trim().lowercase()) {
            "g", "gr", "gramas" -> safeQty / 1000.0
            "ml" -> safeQty / 1000.0
            else -> safeQty
        }.coerceAtLeast(0.0001)

        val regularUnitPrice = round2(parsed.regularPrice / standardQuantity)

        val effectivePrice = when {
            parsed.promoPrice != null && parsed.promoPrice > 0.0 -> parsed.promoPrice
            else -> parsed.regularPrice
        }
        val effectiveUnitPrice = round2(effectivePrice / standardQuantity)

        val discountPercent = if (parsed.promoPrice != null && parsed.regularPrice > 0.0) {
            ((parsed.regularPrice - parsed.promoPrice) / parsed.regularPrice) * 100.0
        } else {
            0.0
        }

        // Detect fake promo: promo price >= regular price, or declared promo with < 3% savings
        val hasDeclaredPromo = parsed.promoPrice != null || parsed.promoCondition != "none"
        val isFakePromo = hasDeclaredPromo && (
            effectiveUnitPrice >= regularUnitPrice ||
                discountPercent < FAKE_PROMO_THRESHOLD_PERCENT
            )

        return UnitPriceResult(
            standardUnit = standardUnit,
            standardQuantity = standardQuantity,
            regularUnitPrice = regularUnitPrice,
            effectivePrice = round2(effectivePrice),
            effectiveUnitPrice = effectiveUnitPrice,
            discountPercent = round2(discountPercent),
            isFakePromo = isFakePromo
        )
    }

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
