package com.example.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.GuardrailsConfig
import com.example.data.repository.PriceTrackerRepository
import com.example.data.repository.ResolvedStoreStatus
import com.example.data.repository.TagPipelineInput
import com.example.domain.model.BrlFormatter
import com.example.domain.model.CartItem
import com.example.domain.model.EvaluatedShelfItem
import com.example.domain.model.HudScanMode
import com.example.domain.model.NormalizedBounds
import com.example.domain.slm.LocalLabelParser
import com.example.vision.StabilizedLabelResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScannerUiState(
    val scanMode: HudScanMode = HudScanMode.SHELF_HUD,
    val visibleTags: List<EvaluatedShelfItem> = emptyList(),
    val cartItems: List<CartItem> = emptyList(),
    val cartTotalBrl: Double = 0.0,
    val maxBudgetBrl: Double = 350.0,
    val activeStoreName: String = "Mercado Local",
    val storeStatus: ResolvedStoreStatus = ResolvedStoreStatus(),
    val engineName: String = "",
    val pendingConfirmationTag: EvaluatedShelfItem? = null,
    val detectedQrUrl: String? = null,
    val statusBanner: String? = null
) {
    val isOverBudget: Boolean
        get() = maxBudgetBrl > 0.0 && cartTotalBrl > maxBudgetBrl
}

class ScannerViewModel(
    private val repository: PriceTrackerRepository,
    private val localLabelParser: LocalLabelParser
) : ViewModel() {

    private val _scanMode = MutableStateFlow(HudScanMode.SHELF_HUD)
    private val _visibleTags = MutableStateFlow<List<EvaluatedShelfItem>>(emptyList())
    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    private val _pendingConfirmationTag = MutableStateFlow<EvaluatedShelfItem?>(null)
    private val _detectedQrUrl = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private val configFlow: StateFlow<GuardrailsConfig> = repository.guardrailsConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GuardrailsConfig())

    init {
        refreshGpsStore(forceRefresh = false, showFeedbackBanner = false)
    }

    val uiState: StateFlow<ScannerUiState> = combine(
        _scanMode,
        _visibleTags,
        _cartItems,
        configFlow,
        combine(
            _pendingConfirmationTag,
            _detectedQrUrl,
            _statusBanner,
            repository.resolvedStoreStatus
        ) { pending, qr, banner, storeStatus ->
            ScannerExtras(pending, qr, banner, storeStatus)
        }
    ) { mode, tags, cart, config, extras ->
        val resolvedName = if (extras.storeStatus.isGoogleMapsMatched || extras.storeStatus.hasGpsFix) {
            extras.storeStatus.storeName
        } else {
            config.activeStoreName
        }
        ScannerUiState(
            scanMode = mode,
            visibleTags = tags,
            cartItems = cart,
            cartTotalBrl = cart.sumOf { it.effectivePrice * it.quantity },
            maxBudgetBrl = config.maxBudgetBrl,
            activeStoreName = resolvedName,
            storeStatus = extras.storeStatus,
            engineName = localLabelParser.engineName,
            pendingConfirmationTag = extras.pending,
            detectedQrUrl = extras.qr,
            statusBanner = extras.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScannerUiState(engineName = localLabelParser.engineName)
    )

    private data class ScannerExtras(
        val pending: EvaluatedShelfItem?,
        val qr: String?,
        val banner: String?,
        val storeStatus: ResolvedStoreStatus
    )

    fun refreshGpsStore(forceRefresh: Boolean = true, showFeedbackBanner: Boolean = true) {
        viewModelScope.launch {
            val status = repository.resolveAndSyncCurrentStore(forceRefresh = forceRefresh)
            if (showFeedbackBanner) {
                _statusBanner.value = "${status.storeName}: ${status.statusMessage}"
            } else if (status.wasAutoInserted && status.isGoogleMapsMatched) {
                _statusBanner.value = "Comércio identificado via Google Maps: ${status.storeName}"
            }
        }
    }

    fun setScanMode(mode: HudScanMode) {
        _scanMode.value = mode
        if (mode != HudScanMode.NFCE_QR) {
            _detectedQrUrl.value = null
        }
    }

    fun onStabilizedLabels(results: List<StabilizedLabelResult>) {
        if (results.isEmpty()) {
            _visibleTags.value = emptyList()
            return
        }
        viewModelScope.launch {
            val inputs = results.map {
                TagPipelineInput(
                    trackingId = it.trackingId,
                    rawText = it.rawText,
                    parsed = it.parsed,
                    bounds = it.bounds
                )
            }
            val evaluated = repository.evaluateAndPersistShelfTags(inputs, persistVerified = true)
            _visibleTags.value = evaluated
        }
    }

    fun evaluateManualLabel(rawLabelText: String) {
        viewModelScope.launch {
            val parsed = localLabelParser.parseLabel(rawLabelText)
            if (parsed == null) {
                _statusBanner.value = "Não foi possível extrair preço/medida desta etiqueta."
                return@launch
            }
            val evaluated = repository.evaluateAndPersistShelfTags(
                inputs = listOf(
                    TagPipelineInput(
                        trackingId = "manual_${System.currentTimeMillis()}",
                        rawText = rawLabelText,
                        parsed = parsed,
                        bounds = NormalizedBounds(0.14f, 0.34f, 0.86f, 0.56f)
                    )
                ),
                persistVerified = true
            )
            _visibleTags.value = evaluated
            if (evaluated.isNotEmpty()) {
                _statusBanner.value = "Etiqueta avaliada: ${evaluated.first().parsed.productName}"
            }
        }
    }

    fun onQrScanned(payload: String) {
        _detectedQrUrl.value = payload
    }

    fun clearDetectedQr() {
        _detectedQrUrl.value = null
    }

    fun onTagTapped(item: EvaluatedShelfItem) {
        if (item.needsConfirmation) {
            _pendingConfirmationTag.value = item
            return
        }
        addToCart(item)
    }

    fun confirmOutlierTag() {
        val target = _pendingConfirmationTag.value ?: return
        _pendingConfirmationTag.value = null
        viewModelScope.launch {
            repository.confirmAndSaveOutlier(target)
            _visibleTags.update { list ->
                list.map {
                    if (it.trackingId == target.trackingId) {
                        it.copy(needsConfirmation = false, verdictReason = "Confirmado pelo usuário")
                    } else it
                }
            }
            _statusBanner.value = "Preço confirmado e salvo no histórico."
        }
    }

    fun dismissConfirmationDialog() {
        _pendingConfirmationTag.value = null
    }

    fun addToCart(item: EvaluatedShelfItem) {
        val unitFormatted = BrlFormatter.formatUnitPrice(
            item.unitPriceResult.effectiveUnitPrice,
            item.unitPriceResult.standardUnit
        )
        val key = "${item.parsed.productName.lowercase()}_${item.unitPriceResult.effectivePrice}"
        _cartItems.update { current ->
            val existing = current.find { it.id == key }
            if (existing != null) {
                current.map { if (it.id == key) it.copy(quantity = it.quantity + 1) else it }
            } else {
                current + CartItem(
                    id = key,
                    productName = item.parsed.productName,
                    brand = item.parsed.brand,
                    unitPriceFormatted = unitFormatted,
                    unitPriceValue = item.unitPriceResult.effectiveUnitPrice,
                    effectivePrice = item.unitPriceResult.effectivePrice,
                    quantity = 1,
                    verdict = item.verdict
                )
            }
        }
        _statusBanner.value = "+1 ${item.parsed.productName} no Carrinho Rápido"
    }

    fun updateCartItemQuantity(itemId: String, delta: Int) {
        _cartItems.update { current ->
            current.mapNotNull { item ->
                if (item.id == itemId) {
                    val nextQty = item.quantity + delta
                    if (nextQty <= 0) null else item.copy(quantity = nextQty)
                } else item
            }
        }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }
}
