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
import com.example.data.location.GeoMath
import com.example.data.location.GeoSnapshot
import com.example.data.location.GeohashEncoder
import com.example.data.location.GoogleMapsStoreMatcher
import com.example.data.location.GooglePlacesMatchOutcome
import com.example.data.location.LocationProvider
import com.example.data.location.StorePlaceMatcher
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

data class ResolvedStoreStatus(
    val storeId: Long? = null,
    val storeName: String = "Mercado Local",
    val address: String? = null,
    val category: String? = null,
    val googlePlaceId: String? = null,
    val isGoogleMapsMatched: Boolean = false,
    val wasAutoInserted: Boolean = false,
    val hasGpsFix: Boolean = false,
    val distanceMeters: Double? = null,
    val isResolving: Boolean = false,
    val statusMessage: String = "Aguardando GPS para identificar o comércio"
)

class PriceTrackerRepository(
    private val context: Context,
    private val storeDao: StoreDao,
    private val productDao: ProductDao,
    private val priceRecordDao: PriceRecordDao,
    private val preferences: GuardrailsPreferences,
    private val locationProvider: LocationProvider,
    private val storePlaceMatcher: StorePlaceMatcher = GoogleMapsStoreMatcher(),
    private val locationFetcher: suspend () -> GeoSnapshot = { locationProvider.getApproximateLocation() }
) {
    private val writeMutex = Mutex()

    private val _resolvedStoreStatus = MutableStateFlow(ResolvedStoreStatus())
    val resolvedStoreStatus: StateFlow<ResolvedStoreStatus> = _resolvedStoreStatus.asStateFlow()

    val allRecordsWithDetails: Flow<List<PriceRecordWithDetails>> =
        priceRecordDao.observeAllRecordsWithDetails()

    val allStores: Flow<List<StoreEntity>> = storeDao.observeAllStores()

    val pendingSyncCount: Flow<Int> = priceRecordDao.observePendingSyncCount()

    val guardrailsConfig: Flow<GuardrailsConfig> = preferences.configFlow

    fun observeProductHistory(productId: Long): Flow<List<PriceRecordWithDetails>> =
        priceRecordDao.observeHistoryForProduct(productId)

    /**
     * Cross-references current GPS coordinates with Google Maps Places Nearby Search.
     * If the matched commerce does not exist in Room yet, automatically inserts it
     * and updates the active store status so scanned products & prices link to it.
     */
    suspend fun resolveAndSyncCurrentStore(forceRefresh: Boolean = false): ResolvedStoreStatus {
        val current = _resolvedStoreStatus.value
        _resolvedStoreStatus.value = current.copy(isResolving = true)

        val config = preferences.configFlow.first()
        return writeMutex.withLock {
            val status = resolveStoreInternalLocked(
                preferredStoreName = config.activeStoreName,
                preferExplicitName = false,
                forceRefresh = forceRefresh
            )
            _resolvedStoreStatus.value = status
            status
        }
    }

    /**
     * Evaluates a batch of stabilized OCR+SLM tag reads against 30-day local history,
     * applies deterministic UnitPriceCalculator + PriceGuardrails + ShelfComparator,
     * and persists verified non-outlier reads linked to the GPS+Google Maps matched commerce.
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
                    storeNameOverride = config.activeStoreName,
                    preferExplicitStoreName = false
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
            preferExplicitStoreName = false,
            forceInsert = true
        ) ?: 0L
    }

    suspend fun importNfceReceipt(receipt: NfceReceiptResult): Int {
        val config = preferences.configFlow.first()
        val twelveHoursAgo = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(12)
        val hasReceiptStoreName = !receipt.storeName.isNullOrBlank()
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
                preferExplicitStoreName = hasReceiptStoreName,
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
        preferExplicitStoreName: Boolean,
        forceInsert: Boolean = false
    ): Long? = writeMutex.withLock {
        val now = System.currentTimeMillis()
        val resolvedStatus = resolveStoreInternalLocked(
            preferredStoreName = storeNameOverride,
            preferExplicitName = preferExplicitStoreName,
            forceRefresh = false
        )
        if (!preferExplicitStoreName) {
            _resolvedStoreStatus.value = resolvedStatus
        }
        val storeId = resolvedStatus.storeId ?: 1L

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
            val recentSameStore = priceRecordDao.getRecentAtStoreId(
                productId = productId,
                storeId = storeId,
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

    private suspend fun resolveStoreInternalLocked(
        preferredStoreName: String?,
        preferExplicitName: Boolean,
        forceRefresh: Boolean
    ): ResolvedStoreStatus {
        val geo = locationFetcher()
        val now = System.currentTimeMillis()
        val cleanFallback = preferredStoreName?.trim()?.takeIf { it.isNotEmpty() } ?: "Mercado Local"

        if (geo.hasGpsFix) {
            val placesOutcome = storePlaceMatcher.findNearestCommerce(
                latitude = geo.latitude,
                longitude = geo.longitude,
                forceRefresh = forceRefresh
            )

            if (placesOutcome is GooglePlacesMatchOutcome.Matched) {
                val place = placesOutcome.place
                val useGooglePlace = !preferExplicitName || namesLooselyMatch(cleanFallback, place.name)
                if (useGooglePlace) {
                    val placeGeohash = GeohashEncoder.encode(place.latitude, place.longitude, precision = 7)
                    val existingByPlace = storeDao.getByGooglePlaceId(place.placeId)
                    val storeId: Long
                    val wasInserted: Boolean

                    if (existingByPlace != null) {
                        storeDao.touchStoreDetails(
                            id = existingByPlace.id,
                            name = place.name,
                            latitude = place.latitude,
                            longitude = place.longitude,
                            geohash = placeGeohash,
                            googlePlaceId = place.placeId,
                            address = place.address,
                            category = place.category,
                            isAutoMatched = true,
                            timestamp = now
                        )
                        storeId = existingByPlace.id
                        wasInserted = false
                    } else {
                        val insertedId = storeDao.insert(
                            StoreEntity(
                                name = place.name,
                                latitude = place.latitude,
                                longitude = place.longitude,
                                geohash = placeGeohash,
                                lastVisitedAt = now,
                                googlePlaceId = place.placeId,
                                address = place.address,
                                category = place.category,
                                isAutoMatched = true
                            )
                        )
                        if (insertedId > 0L) {
                            storeId = insertedId
                            wasInserted = true
                        } else {
                            storeId = storeDao.getByGooglePlaceId(place.placeId)?.id
                                ?: storeDao.getByGeohash(placeGeohash)?.id
                                ?: 1L
                            wasInserted = false
                        }
                    }

                    if (cleanFallback != place.name) {
                        preferences.setActiveStoreName(place.name)
                    }

                    val distRounded = place.distanceMeters.roundToInt()
                    val actionPrefix = if (wasInserted) "Novo comércio inserido" else "Comércio vinculado"
                    return ResolvedStoreStatus(
                        storeId = storeId,
                        storeName = place.name,
                        address = place.address,
                        category = place.category,
                        googlePlaceId = place.placeId,
                        isGoogleMapsMatched = true,
                        wasAutoInserted = wasInserted,
                        hasGpsFix = true,
                        distanceMeters = place.distanceMeters,
                        isResolving = false,
                        statusMessage = "$actionPrefix via Google Maps (${distRounded}m)"
                    )
                }
            }

            // GPS fix available, fallback to nearest existing store (< 100m) or auto-insert local GPS store
            val nearbyStores = storeDao.getAllStoresList()
                .filter { it.geohash != "local00" }
                .map { store ->
                    store to GeoMath.haversineMeters(geo.latitude, geo.longitude, store.latitude, store.longitude)
                }
                .filter { (_, dist) -> dist <= 100.0 }

            val matchingNamedStore = if (preferExplicitName) {
                nearbyStores.firstOrNull { (store, _) -> namesLooselyMatch(cleanFallback, store.name) }
            } else {
                nearbyStores.minByOrNull { (store, dist) ->
                    dist - if (store.isAutoMatched) 25.0 else 0.0
                }
            }

            val statusNote = when (placesOutcome) {
                is GooglePlacesMatchOutcome.MissingApiKey ->
                    "GPS ativo • Configure GOOGLE_MAPS_API_KEY nos Secrets"
                is GooglePlacesMatchOutcome.NoNearbyCommerce ->
                    "GPS ativo • Sem comércio no Maps a 150m; registro local"
                is GooglePlacesMatchOutcome.NetworkOrApiError ->
                    "GPS ativo • Maps indisponível (${placesOutcome.message})"
                is GooglePlacesMatchOutcome.Matched ->
                    "Comércio da NFC-e mantido separadamente do GPS atual"
            }

            if (matchingNamedStore != null) {
                val (store, dist) = matchingNamedStore
                val updatedName = if (preferExplicitName) cleanFallback else store.name
                storeDao.touchStore(store.id, updatedName, now)
                if (!preferExplicitName && cleanFallback != updatedName) {
                    preferences.setActiveStoreName(updatedName)
                }
                return ResolvedStoreStatus(
                    storeId = store.id,
                    storeName = updatedName,
                    address = store.address,
                    category = store.category,
                    googlePlaceId = store.googlePlaceId,
                    isGoogleMapsMatched = store.isAutoMatched,
                    wasAutoInserted = false,
                    hasGpsFix = true,
                    distanceMeters = dist,
                    isResolving = false,
                    statusMessage = statusNote
                )
            }

            val autoLocalName = if (cleanFallback == "Mercado Local" && !preferExplicitName) {
                "Comércio ${geo.geohash.take(5).uppercase()}"
            } else {
                cleanFallback
            }

            val insertedLocalId = storeDao.insert(
                StoreEntity(
                    name = autoLocalName,
                    latitude = geo.latitude,
                    longitude = geo.longitude,
                    geohash = geo.geohash,
                    lastVisitedAt = now,
                    googlePlaceId = null,
                    address = null,
                    category = null,
                    isAutoMatched = false
                )
            )
            val resolvedId = if (insertedLocalId > 0L) {
                insertedLocalId
            } else {
                storeDao.getByGeohashAndName(geo.geohash, autoLocalName)?.id
                    ?: storeDao.getByGeohash(geo.geohash)?.id
                    ?: 1L
            }

            if (!preferExplicitName && cleanFallback != autoLocalName) {
                preferences.setActiveStoreName(autoLocalName)
            }

            return ResolvedStoreStatus(
                storeId = resolvedId,
                storeName = autoLocalName,
                address = null,
                category = null,
                googlePlaceId = null,
                isGoogleMapsMatched = false,
                wasAutoInserted = insertedLocalId > 0L,
                hasGpsFix = true,
                distanceMeters = 0.0,
                isResolving = false,
                statusMessage = statusNote
            )
        }

        // Offline / No GPS permission fallback
        val existingOffline = storeDao.getByGeohashAndName("local00", cleanFallback)
            ?: if (!preferExplicitName) storeDao.getByGeohash("local00") else null

        val offlineId: Long
        val wasInserted: Boolean
        val finalName: String

        if (existingOffline != null) {
            finalName = if (preferExplicitName) cleanFallback else existingOffline.name
            storeDao.touchStore(existingOffline.id, finalName, now)
            offlineId = existingOffline.id
            wasInserted = false
        } else {
            finalName = cleanFallback
            val inserted = storeDao.insert(
                StoreEntity(
                    name = finalName,
                    latitude = 0.0,
                    longitude = 0.0,
                    geohash = "local00",
                    lastVisitedAt = now,
                    isAutoMatched = false
                )
            )
            offlineId = if (inserted > 0L) inserted else (storeDao.getByGeohash("local00")?.id ?: 1L)
            wasInserted = inserted > 0L
        }

        return ResolvedStoreStatus(
            storeId = offlineId,
            storeName = finalName,
            address = existingOffline?.address,
            category = existingOffline?.category,
            googlePlaceId = existingOffline?.googlePlaceId,
            isGoogleMapsMatched = existingOffline?.isAutoMatched == true,
            wasAutoInserted = wasInserted,
            hasGpsFix = false,
            distanceMeters = null,
            isResolving = false,
            statusMessage = "Ative o GPS para cruzar com comércios do Google Maps"
        )
    }

    private fun namesLooselyMatch(first: String, second: String): Boolean {
        val tokensA = first.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 4 && it !in GENERIC_STORE_WORDS }
            .toSet()
        val tokensB = second.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 4 && it !in GENERIC_STORE_WORDS }
            .toSet()
        return tokensA.isNotEmpty() && tokensA.any { it in tokensB }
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

    companion object {
        private val GENERIC_STORE_WORDS = setOf(
            "supermercado",
            "mercado",
            "mercearia",
            "comercio",
            "comércio",
            "ltda",
            "eireli",
            "atacado",
            "atacarejo",
            "farmacia",
            "farmácia",
            "drogaria",
            "loja"
        )
    }
}
