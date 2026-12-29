package com.example.data.repository

import android.content.Context
import com.example.data.local.dao.PriceRecordDao
import com.example.data.local.dao.PriceRecordWithDetails
import com.example.data.local.dao.ProductDao
import com.example.data.local.dao.StoreDao
import com.example.data.local.entity.PriceRecordEntity
import com.example.data.local.entity.PriceSource
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PromoType
import com.example.data.local.entity.StoreEntity
import com.example.data.local.entity.SyncStatus
import com.example.data.location.LocationProvider
import com.example.data.preferences.GuardrailsConfig
import com.example.data.preferences.GuardrailsPreferences
import com.example.data.sync.SyncQueueScheduler
import com.example.domain.calculator.PriceGuardrails
import com.example.domain.calculator.ShelfCandidate
import com.example.domain.calculator.ShelfComparator
import com.example.domain.calculator.UnitPriceCalculator
import com.example.domain.model.BrlFormatter
import com.example.domain.model.EvaluatedShelfItem
import com.example.domain.model.HistoricalDelta
import com.example.domain.model.NormalizedBounds
import com.example.domain.model.NormalizedUnit
import com.example.domain.model.ParsedLabelDto
import com.example.domain.nfce.NfceReceiptResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class TagPipelineInput(
    val trackingId: String,
    val rawText: String,
    val parsed: ParsedLabelDto,
    val bounds: NormalizedBounds
)

class PriceTrackerRepository(
    private val context: Context,
    private val storeDao: StoreDao,
    private val productDao: ProductDao,
    private val priceRecordDao: PriceRecordDao,
    private val preferences: GuardrailsPreferences,
    private val locationProvider: LocationProvider
) {
    private val writeMutex = Mutex()

    val allRecordsWithDetails: Flow<List<PriceRecordWithDetails>> =
        priceRecordDao.observeAllRecordsWithDetails()

    val allStores: Flow<List<StoreEntity>> = storeDao.observeAllStores()

    val pendingSyncCount: Flow<Int> = priceRecordDao.observePendingSyncCount()

    val guardrailsConfig: Flow<GuardrailsConfig> = preferences.configFlow

    fun observeProductHistory(productId: Long): Flow<List<PriceRecordWithDetails>> =
        priceRecordDao.observeHistoryForProduct(productId)

    /**
     * Evaluates a batch of stabilized OCR+SLM tag reads against 30-day local history,
     * applies deterministic UnitPriceCalculator + PriceGuardrails + ShelfComparator,
     * and persists verified non-outlier reads with 12h store geohash deduplication.
     */
    suspend fun evaluateAndPersistShelfTags(
        inputs: List<TagPipelineInput>,
        persistVerified: Boolean = true
    ): List<EvaluatedShelfItem> {
        if (inputs.isEmpty()) return emptyList()

        val config = preferences.configFlow.first()
        val now = System.currentTimeMillis()
        val thirtyDaysAgo = now - TimeUnit.DAYS.toMillis(30)
        val twelveHoursAgo = now - TimeUnit.HOURS.toMillis(12)

        val candidates = mutableListOf<ShelfCandidate>()

        for (input in inputs) {
            val unitResult = UnitPriceCalculator.calculate(input.parsed)
            val recentVerified = priceRecordDao.getRecentVerifiedForProductName(
                normalizedName = input.parsed.productName,
                standardUnit = unitResult.standardUnit.dbKey,
                sinceTimestamp = thirtyDaysAgo
            )

            val medianUnitPrice = PriceGuardrails.computeMedian(recentVerified.map { it.unitPrice })
            val latestRecord = recentVerified.firstOrNull()
            val min30Days = recentVerified.minOfOrNull { it.unitPrice }

            val deltaPercent = latestRecord?.let { prev ->
                if (prev.unitPrice > 0.0) {
                    ((unitResult.effectiveUnitPrice - prev.unitPrice) / prev.unitPrice) * 100.0
                } else null
            }

            val isThirtyDayLow = min30Days != null && unitResult.effectiveUnitPrice <= min30Days + 0.01

            val deltaLabel = when {
                isThirtyDayLow -> "Menor preço em 30 dias!"
                deltaPercent != null && latestRecord != null -> {
                    val sign = if (deltaPercent >= 0) "+" else ""
                    "$sign${deltaPercent.roundToInt()}% desde ${BrlFormatter.formatShortDate(latestRecord.timestamp)}"
                }
                else -> null
            }

            val historicalDelta = HistoricalDelta(
                medianUnitPrice = medianUnitPrice,
                deltaPercentVsLast = deltaPercent,
                deltaLabel = deltaLabel,
                isThirtyDayLow = isThirtyDayLow
            )

            val guardrail = PriceGuardrails.evaluate(
                parsed = input.parsed,
                unitPriceResult = unitResult,
                historicalDelta = historicalDelta,
                config = config,
                rawText = input.rawText
            )

            if (guardrail.isRejected) continue

            var savedId: Long? = null
            if (persistVerified && !guardrail.needsConfirmation) {
                savedId = saveIfNotDuplicate(
                    parsed = input.parsed,
                    effectivePrice = unitResult.effectivePrice,
                    unitPrice = unitResult.effectiveUnitPrice,
                    standardUnit = unitResult.standardUnit,
                    standardQuantity = unitResult.standardQuantity,
                    source = PriceSource.CAMERA_OCR,
                    isVerified = true,
                    twelveHoursAgo = twelveHoursAgo,
                    storeNameOverride = config.activeStoreName
                )
            }

            candidates += ShelfCandidate(
                trackingId = input.trackingId,
                rawText = input.rawText,
                parsed = input.parsed,
                unitPriceResult = unitResult,
                guardrail = guardrail,
                historicalDelta = historicalDelta,
                bounds = input.bounds,
                savedRecordId = savedId
            )
        }

        return ShelfComparator.compare(candidates)
    }

    /**
     * Explicit user confirmation for a ±60% outlier read flagged as NEEDS_CONFIRMATION.
     */
    suspend fun confirmAndSaveOutlier(item: EvaluatedShelfItem): Long {
        val config = preferences.configFlow.first()
        val twelveHoursAgo = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(12)
        return saveIfNotDuplicate(
            parsed = item.parsed,
            effectivePrice = item.unitPriceResult.effectivePrice,
            unitPrice = item.unitPriceResult.effectiveUnitPrice,
            standardUnit = item.unitPriceResult.standardUnit,
            standardQuantity = item.unitPriceResult.standardQuantity,
            source = PriceSource.CAMERA_OCR,
            isVerified = true,
            twelveHoursAgo = twelveHoursAgo,
            storeNameOverride = config.activeStoreName,
            forceInsert = true
        ) ?: 0L
    }

    suspend fun importNfceReceipt(receipt: NfceReceiptResult): Int {
        val config = preferences.configFlow.first()
        val twelveHoursAgo = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(12)
        val storeName = receipt.storeName?.takeIf { it.isNotBlank() } ?: config.activeStoreName
        var insertedCount = 0

        for (item in receipt.items) {
            val dto = ParsedLabelDto(
                productName = item.name,
                brand = null,
                netQuantity = item.quantity,
                unit = item.unit,
                regularPrice = item.totalPrice,
                promoPrice = null,
                promoCondition = "none",
                minQty = 1,
                confidence = 0.99
            )
            val calc = UnitPriceCalculator.calculate(dto)
            val id = saveIfNotDuplicate(
                parsed = dto,
                effectivePrice = calc.effectivePrice,
                unitPrice = calc.effectiveUnitPrice,
                standardUnit = calc.standardUnit,
                standardQuantity = calc.standardQuantity,
                source = PriceSource.NFCE_QR,
                isVerified = true,
                twelveHoursAgo = twelveHoursAgo,
                storeNameOverride = storeName,
                forceInsert = true
            )
            if (id != null) insertedCount++
        }

        if (insertedCount > 0 && config.anonymousSyncEnabled) {
            SyncQueueScheduler.enqueueImmediate(context)
        }
        return insertedCount
    }

    fun triggerSyncNow() {
        SyncQueueScheduler.enqueueImmediate(context)
    }

    private suspend fun saveIfNotDuplicate(
        parsed: ParsedLabelDto,
        effectivePrice: Double,
        unitPrice: Double,
        standardUnit: NormalizedUnit,
        standardQuantity: Double,
        source: PriceSource,
        isVerified: Boolean,
        twelveHoursAgo: Long,
        storeNameOverride: String,
        forceInsert: Boolean = false
    ): Long? = writeMutex.withLock {
        val geo = locationProvider.getApproximateLocation()
        val now = System.currentTimeMillis()

        val existingStore = storeDao.getByGeohash(geo.geohash)
        val storeId = if (existingStore != null) {
            storeDao.touchStore(existingStore.id, storeNameOverride, now)
            existingStore.id
        } else {
            val inserted = storeDao.insert(
                StoreEntity(
                    name = storeNameOverride,
                    latitude = geo.latitude,
                    longitude = geo.longitude,
                    geohash = geo.geohash,
                    lastVisitedAt = now
                )
            )
            if (inserted > 0L) inserted else (storeDao.getByGeohash(geo.geohash)?.id ?: 1L)
        }

        val existingProduct = productDao.findExact(
            normalizedName = parsed.productName,
            standardUnit = standardUnit.dbKey,
            packageSize = standardQuantity
        )
        val productId = existingProduct?.id ?: productDao.insert(
            ProductEntity(
                normalizedName = parsed.productName,
                brand = parsed.brand,
                category = inferCategory(parsed.productName),
                standardUnit = standardUnit.dbKey,
                packageSize = standardQuantity
            )
        )

        if (!forceInsert) {
            val recentSameStore = priceRecordDao.getRecentAtStoreGeohash(
                productId = productId,
                geohash = geo.geohash,
                sinceTimestamp = twelveHoursAgo
            )
            if (recentSameStore != null && kotlin.math.abs(recentSameStore.price - effectivePrice) < 0.01) {
                return@withLock recentSameStore.id
            }
        }

        val promoType = when (parsed.promoCondition) {
            "wholesale_min_qty" -> PromoType.WHOLESALE_MIN_QTY.name
            "loyalty_club" -> PromoType.LOYALTY_CLUB.name
            else -> if (parsed.promoPrice != null) PromoType.DIRECT_DISCOUNT.name else PromoType.NONE.name
        }

        val recordId = priceRecordDao.insert(
            PriceRecordEntity(
                productId = productId,
                storeId = storeId,
                price = effectivePrice,
                unitPrice = unitPrice,
                promoType = promoType,
                source = source.name,
                timestamp = now,
                isVerified = isVerified,
                syncStatus = SyncStatus.PENDING.name
            )
        )
        return@withLock recordId
    }

    private fun inferCategory(name: String): String {
        val lower = name.lowercase()
        return when {
            listOf("arroz", "feijão", "feijao", "macarrão", "macarrao", "açúcar", "acucar", "café", "cafe", "óleo", "oleo", "farinha").any(lower::contains) -> "Mercearia"
            listOf("leite", "queijo", "iogurte", "manteiga", "requeijão", "requeijao").any(lower::contains) -> "Laticínios"
            listOf("sabão", "sabao", "detergente", "amaciante", "desinfetante", "álcool", "alcool").any(lower::contains) -> "Limpeza"
            listOf("shampoo", "sabonete", "creme dental", "desodorante", "papel").any(lower::contains) -> "Higiene"
            listOf("cerveja", "refrigerante", "suco", "água", "agua", "vinho").any(lower::contains) -> "Bebidas"
            listOf("carne", "frango", "filé", "file", "picanha", "linguiça", "linguica").any(lower::contains) -> "Açougue"
            else -> "Geral"
        }
    }
}
