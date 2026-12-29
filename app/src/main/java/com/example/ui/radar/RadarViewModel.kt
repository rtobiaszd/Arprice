package com.example.ui.radar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.dao.PriceRecordWithDetails
import com.example.data.local.entity.StoreEntity
import com.example.data.repository.PriceTrackerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ProductSummary(
    val productId: Long,
    val productName: String,
    val brand: String?,
    val category: String,
    val standardUnit: String,
    val latestUnitPrice: Double,
    val latestPrice: Double,
    val latestStoreName: String,
    val latestTimestamp: Long,
    val deltaPercent: Double?,
    val history: List<PriceRecordWithDetails>
)

data class RadarUiState(
    val searchQuery: String = "",
    val products: List<ProductSummary> = emptyList(),
    val stores: List<StoreEntity> = emptyList(),
    val selectedProduct: ProductSummary? = null,
    val pendingSyncCount: Int = 0
)

class RadarViewModel(
    private val repository: PriceTrackerRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedProductId = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<RadarUiState> = combine(
        _searchQuery,
        _selectedProductId,
        repository.allRecordsWithDetails,
        repository.allStores,
        repository.pendingSyncCount
    ) { query, selectedId, records, stores, pendingCount ->
        val grouped = records.groupBy { it.productId }
        val summaries = grouped.mapNotNull { (productId, list) ->
            val sortedDesc = list.sortedByDescending { it.timestamp }
            val latest = sortedDesc.firstOrNull() ?: return@mapNotNull null
            val previous = sortedDesc.getOrNull(1)
            val delta = if (previous != null && previous.unitPrice > 0.0) {
                ((latest.unitPrice - previous.unitPrice) / previous.unitPrice) * 100.0
            } else null

            ProductSummary(
                productId = productId,
                productName = latest.productName,
                brand = latest.brand,
                category = latest.category,
                standardUnit = latest.standardUnit,
                latestUnitPrice = latest.unitPrice,
                latestPrice = latest.price,
                latestStoreName = latest.storeName,
                latestTimestamp = latest.timestamp,
                deltaPercent = delta,
                history = list.sortedBy { it.timestamp }
            )
        }.filter { summary ->
            val q = query.trim().lowercase()
            q.isEmpty() ||
                summary.productName.lowercase().contains(q) ||
                (summary.brand?.lowercase()?.contains(q) == true) ||
                summary.category.lowercase().contains(q)
        }.sortedByDescending { it.latestTimestamp }

        val selected = summaries.find { it.productId == selectedId } ?: summaries.firstOrNull()

        RadarUiState(
            searchQuery = query,
            products = summaries,
            stores = stores,
            selectedProduct = selected,
            pendingSyncCount = pendingCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RadarUiState()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun selectProduct(productId: Long) {
        _selectedProductId.value = productId
    }

    fun triggerSyncNow() {
        repository.triggerSyncNow()
    }
}
