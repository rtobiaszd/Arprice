package com.example.domain.calculator

import com.example.data.preferences.GuardrailsConfig
import com.example.domain.model.HistoricalDelta
import com.example.domain.model.ParsedLabelDto
import com.example.domain.model.UnitPriceResult
import kotlin.math.abs
import kotlin.math.roundToInt

data class GuardrailCheckResult(
    val isRejected: Boolean,
    val rejectionReason: String? = null,
    val needsConfirmation: Boolean = false,
    val confirmationReason: String? = null,
    val forbiddenHits: List<String> = emptyList()
)

object PriceGuardrails {

    const val MIN_VALID_PRICE_BRL = 0.05
    const val MAX_VALID_PRICE_BRL = 50000.0
    const val OUTLIER_DEVIATION_THRESHOLD = 0.60 // ±60% from 30-day median

    fun evaluate(
        parsed: ParsedLabelDto,
        unitPriceResult: UnitPriceResult,
        historicalDelta: HistoricalDelta?,
        config: GuardrailsConfig,
        rawText: String
    ): GuardrailCheckResult {
        val price = unitPriceResult.effectivePrice

        if (!price.isFinite() || price <= MIN_VALID_PRICE_BRL || price > MAX_VALID_PRICE_BRL) {
            return GuardrailCheckResult(
                isRejected = true,
                rejectionReason = "Preço fora da faixa plausível (R$ 0,05 – R$ 50.000)"
            )
        }

        if (!unitPriceResult.effectiveUnitPrice.isFinite() || unitPriceResult.effectiveUnitPrice <= 0.0) {
            return GuardrailCheckResult(
                isRejected = true,
                rejectionReason = "Quantidade líquida inválida"
            )
        }

        val forbiddenHits = findForbiddenKeywords(
            haystack = "${parsed.productName} ${parsed.brand.orEmpty()} $rawText",
            keywords = config.forbiddenKeywords
        )

        val median = historicalDelta?.medianUnitPrice
        if (median != null && median > 0.0) {
            val relativeDiff = abs(unitPriceResult.effectiveUnitPrice - median) / median
            if (relativeDiff > OUTLIER_DEVIATION_THRESHOLD) {
                val pct = (relativeDiff * 100.0).roundToInt()
                return GuardrailCheckResult(
                    isRejected = false,
                    needsConfirmation = true,
                    confirmationReason = "Desvio de $pct% vs mediana de 30 dias — confirmar leitura",
                    forbiddenHits = forbiddenHits
                )
            }
        }

        if (parsed.confidence < 0.55) {
            return GuardrailCheckResult(
                isRejected = false,
                needsConfirmation = true,
                confirmationReason = "Baixa confiança na leitura — confirmar etiqueta",
                forbiddenHits = forbiddenHits
            )
        }

        return GuardrailCheckResult(
            isRejected = false,
            needsConfirmation = false,
            forbiddenHits = forbiddenHits
        )
    }

    fun findForbiddenKeywords(haystack: String, keywords: List<String>): List<String> {
        if (keywords.isEmpty()) return emptyList()
        val normalized = haystack.lowercase()
        return keywords.filter { kw ->
            val trimmed = kw.trim().lowercase()
            trimmed.isNotEmpty() && normalized.contains(trimmed)
        }
    }

    fun computeMedian(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }
}
