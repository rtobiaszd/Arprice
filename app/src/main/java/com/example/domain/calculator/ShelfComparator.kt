package com.example.domain.calculator

import com.example.domain.model.EvaluatedShelfItem
import com.example.domain.model.HistoricalDelta
import com.example.domain.model.NormalizedBounds
import com.example.domain.model.ParsedLabelDto
import com.example.domain.model.ShelfVerdict
import com.example.domain.model.UnitPriceResult

data class ShelfCandidate(
    val trackingId: String,
    val rawText: String,
    val parsed: ParsedLabelDto,
    val unitPriceResult: UnitPriceResult,
    val guardrail: GuardrailCheckResult,
    val historicalDelta: HistoricalDelta?,
    val bounds: NormalizedBounds,
    val savedRecordId: Long? = null
)

/**
 * Compares all simultaneously visible shelf items sharing the same standard unit (kg, L, un)
 * and assigns relative verdicts: BEST_VALUE (Green), TRAP_OR_EXPENSIVE (Red),
 * AVERAGE (Yellow), or NEEDS_CONFIRMATION (Yellow dashed).
 */
object ShelfComparator {

    fun compare(candidates: List<ShelfCandidate>): List<EvaluatedShelfItem> {
        if (candidates.isEmpty()) return emptyList()

        val confirmedByUnit = candidates
            .filter { !it.guardrail.needsConfirmation }
            .groupBy { it.unitPriceResult.standardUnit }

        return candidates.map { candidate ->
            if (candidate.guardrail.needsConfirmation) {
                return@map candidate.toEvaluated(
                    verdict = ShelfVerdict.NEEDS_CONFIRMATION,
                    reason = candidate.guardrail.confirmationReason ?: "Confirmar leitura"
                )
            }

            val peers = confirmedByUnit[candidate.unitPriceResult.standardUnit].orEmpty()
            val unitPrice = candidate.unitPriceResult.effectiveUnitPrice

            if (candidate.unitPriceResult.isFakePromo) {
                return@map candidate.toEvaluated(
                    verdict = ShelfVerdict.TRAP_OR_EXPENSIVE,
                    reason = "Pegadinha: desconto real < 3%"
                )
            }

            if (peers.size >= 2) {
                val minUnitPrice = peers.minOf { it.unitPriceResult.effectiveUnitPrice }
                val maxUnitPrice = peers.maxOf { it.unitPriceResult.effectiveUnitPrice }
                val largerPeer = peers.firstOrNull { peer ->
                    peer.unitPriceResult.standardQuantity > candidate.unitPriceResult.standardQuantity &&
                        peer.unitPriceResult.effectiveUnitPrice < unitPrice * 0.95
                }

                when {
                    unitPrice <= minUnitPrice + 0.01 -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.BEST_VALUE,
                            reason = "Melhor custo-benefício na tela"
                        )
                    }
                    largerPeer != null -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.TRAP_OR_EXPENSIVE,
                            reason = "Embalagem menor sai mais cara"
                        )
                    }
                    unitPrice >= maxUnitPrice - 0.01 && unitPrice > minUnitPrice * 1.05 -> {
                        val diffPct = (((unitPrice - minUnitPrice) / minUnitPrice) * 100).toInt()
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.TRAP_OR_EXPENSIVE,
                            reason = "+$diffPct% mais caro que o melhor"
                        )
                    }
                    else -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.AVERAGE,
                            reason = "Preço intermediário na prateleira"
                        )
                    }
                }
            } else {
                val delta = candidate.historicalDelta?.deltaPercentVsLast
                when {
                    candidate.historicalDelta?.isThirtyDayLow == true -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.BEST_VALUE,
                            reason = "Menor preço em 30 dias"
                        )
                    }
                    delta != null && delta <= -5.0 -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.BEST_VALUE,
                            reason = "Abaixo do histórico"
                        )
                    }
                    delta != null && delta >= 15.0 -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.TRAP_OR_EXPENSIVE,
                            reason = "Acima do histórico (+${delta.toInt()}%)"
                        )
                    }
                    candidate.unitPriceResult.discountPercent >= 10.0 -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.BEST_VALUE,
                            reason = "Oferta real (-${candidate.unitPriceResult.discountPercent.toInt()}%)"
                        )
                    }
                    else -> {
                        candidate.toEvaluated(
                            verdict = ShelfVerdict.AVERAGE,
                            reason = "Monitorado no visor"
                        )
                    }
                }
            }
        }
    }

    private fun ShelfCandidate.toEvaluated(
        verdict: ShelfVerdict,
        reason: String
    ): EvaluatedShelfItem = EvaluatedShelfItem(
        trackingId = trackingId,
        rawText = rawText,
        parsed = parsed,
        unitPriceResult = unitPriceResult,
        verdict = verdict,
        verdictReason = reason,
        needsConfirmation = guardrail.needsConfirmation,
        forbiddenHits = guardrail.forbiddenHits,
        historicalDelta = historicalDelta,
        bounds = bounds,
        savedRecordId = savedRecordId
    )
}
