package com.example.ui.nfce

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PriceTrackerRepository
import com.example.domain.nfce.NfceParser
import com.example.domain.nfce.NfceReceiptResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NfceUiState(
    val inputText: String = "",
    val isLoading: Boolean = false,
    val parsedReceipt: NfceReceiptResult? = null,
    val errorMessage: String? = null,
    val importedCount: Int? = null
)

class NfceViewModel(
    private val nfceParser: NfceParser,
    private val repository: PriceTrackerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NfceUiState())
    val uiState: StateFlow<NfceUiState> = _uiState.asStateFlow()

    fun setInitialInputIfEmpty(url: String?) {
        if (!url.isNullOrBlank() && _uiState.value.inputText.isBlank()) {
            _uiState.update { it.copy(inputText = url) }
            parseInput(url)
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(inputText = value, errorMessage = null, importedCount = null) }
    }

    fun parseInput(overrideInput: String? = null) {
        val raw = (overrideInput ?: _uiState.value.inputText).trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Cole a URL do QR Code da SEFAZ, XML ou texto dos itens.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, importedCount = null) }
            val result = nfceParser.fetchAndParse(raw)
            result.fold(
                onSuccess = { receipt ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            parsedReceipt = receipt,
                            errorMessage = if (receipt.items.isEmpty()) "Nenhum item detectado nesta NFC-e." else null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Falha ao processar NFC-e."
                        )
                    }
                }
            )
        }
    }

    fun saveAllToHistory() {
        val receipt = _uiState.value.parsedReceipt ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val saved = repository.importNfceReceipt(receipt)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    importedCount = saved
                )
            }
        }
    }
}
