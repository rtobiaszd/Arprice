package com.example.ui.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.GuardrailsConfig
import com.example.data.preferences.GuardrailsPreferences
import com.example.data.repository.PriceTrackerRepository
import com.example.data.repository.ResolvedStoreStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RulesUiState(
    val config: GuardrailsConfig = GuardrailsConfig(),
    val pendingSyncCount: Int = 0,
    val storeStatus: ResolvedStoreStatus = ResolvedStoreStatus()
)

class RulesViewModel(
    private val preferences: GuardrailsPreferences,
    private val repository: PriceTrackerRepository
) : ViewModel() {

    val uiState: StateFlow<RulesUiState> = combine(
        preferences.configFlow,
        repository.pendingSyncCount,
        repository.resolvedStoreStatus
    ) { config, pending, storeStatus ->
        RulesUiState(
            config = config,
            pendingSyncCount = pending,
            storeStatus = storeStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RulesUiState()
    )

    fun detectStoreFromGps() {
        viewModelScope.launch {
            repository.resolveAndSyncCurrentStore(forceRefresh = true)
        }
    }

    fun updateMaxBudget(budget: Double) {
        viewModelScope.launch {
            preferences.updateMaxBudget(budget)
        }
    }

    fun addForbiddenKeyword(keyword: String) {
        val cleaned = keyword.trim().lowercase()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            val current = uiState.value.config.forbiddenKeywords
            preferences.setForbiddenKeywords(current + cleaned)
        }
    }

    fun removeForbiddenKeyword(keyword: String) {
        viewModelScope.launch {
            val current = uiState.value.config.forbiddenKeywords
            preferences.setForbiddenKeywords(current.filterNot { it.equals(keyword, ignoreCase = true) })
        }
    }

    fun setAnonymousSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAnonymousSyncEnabled(enabled)
        }
    }

    fun setActiveStoreName(name: String) {
        viewModelScope.launch {
            preferences.setActiveStoreName(name)
        }
    }

    fun syncNow() {
        repository.triggerSyncNow()
    }
}
