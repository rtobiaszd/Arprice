package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.guardrailsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "guardrails_prefs"
)

data class GuardrailsConfig(
    val maxBudgetBrl: Double = 350.0,
    val forbiddenKeywords: List<String> = listOf("açúcar", "glúten", "sódio"),
    val anonymousSyncEnabled: Boolean = true,
    val activeStoreName: String = "Mercado Local",
    val lastSyncPayloadJson: String = ""
)

class GuardrailsPreferences(private val context: Context) {

    private object Keys {
        val MAX_BUDGET_BRL = doublePreferencesKey("max_budget_brl")
        val FORBIDDEN_KEYWORDS = stringPreferencesKey("forbidden_keywords")
        val ANONYMOUS_SYNC = booleanPreferencesKey("anonymous_sync_enabled")
        val ACTIVE_STORE_NAME = stringPreferencesKey("active_store_name")
        val LAST_SYNC_PAYLOAD = stringPreferencesKey("last_sync_payload_json")
    }

    val configFlow: Flow<GuardrailsConfig> = context.guardrailsDataStore.data.map { prefs ->
        val rawKeywords = prefs[Keys.FORBIDDEN_KEYWORDS]
        val keywords = if (rawKeywords == null) {
            listOf("açúcar", "glúten", "sódio")
        } else if (rawKeywords.isBlank()) {
            emptyList()
        } else {
            rawKeywords.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        }
        GuardrailsConfig(
            maxBudgetBrl = prefs[Keys.MAX_BUDGET_BRL] ?: 350.0,
            forbiddenKeywords = keywords,
            anonymousSyncEnabled = prefs[Keys.ANONYMOUS_SYNC] ?: true,
            activeStoreName = prefs[Keys.ACTIVE_STORE_NAME] ?: "Mercado Local",
            lastSyncPayloadJson = prefs[Keys.LAST_SYNC_PAYLOAD] ?: ""
        )
    }

    suspend fun updateMaxBudget(budget: Double) {
        context.guardrailsDataStore.edit { prefs ->
            prefs[Keys.MAX_BUDGET_BRL] = budget.coerceIn(10.0, 50000.0)
        }
    }

    suspend fun setForbiddenKeywords(keywords: List<String>) {
        val cleaned = keywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        context.guardrailsDataStore.edit { prefs ->
            prefs[Keys.FORBIDDEN_KEYWORDS] = cleaned.joinToString("|")
        }
    }

    suspend fun setAnonymousSyncEnabled(enabled: Boolean) {
        context.guardrailsDataStore.edit { prefs ->
            prefs[Keys.ANONYMOUS_SYNC] = enabled
        }
    }

    suspend fun setActiveStoreName(name: String) {
        val sanitized = name.trim().ifBlank { "Mercado Local" }
        context.guardrailsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_STORE_NAME] = sanitized
        }
    }

    suspend fun saveLastSyncPayloadJson(json: String) {
        context.guardrailsDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_PAYLOAD] = json
        }
    }
}
