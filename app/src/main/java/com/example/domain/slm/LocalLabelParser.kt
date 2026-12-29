package com.example.domain.slm

import com.example.domain.model.ParsedLabelDto
import kotlinx.serialization.json.Json

/**
 * Decoupled interface for on-device Small Language Model (SLM) label normalization.
 * Ready to be backed by MediaPipe LLM Inference or llama.cpp (e.g., Qwen 2.5 1.5B / Gemma 3 1B 4-bit).
 * Receives ONLY sanitized OCR label text (never images or long chat history).
 */
interface LocalLabelParser {
    val engineName: String
    suspend fun parseLabel(rawLabelText: String): ParsedLabelDto?
}

/**
 * Adapter contract for quantized local LLM runtimes (MediaPipe LlmInference or JNI llama.cpp).
 * Implementations should enforce low temperature (0.0 - 0.1) and short max tokens (<= 192).
 */
interface LocalLlmInferenceAdapter {
    val modelDisplayName: String
    fun isModelLoaded(): Boolean
    suspend fun generateJson(systemPrompt: String, sanitizedTagText: String): String?
}

class NoOpLocalLlmAdapter : LocalLlmInferenceAdapter {
    override val modelDisplayName: String = "Nenhum modelo GGUF/Task carregado"
    override fun isModelLoaded(): Boolean = false
    override suspend fun generateJson(systemPrompt: String, sanitizedTagText: String): String? = null
}

/**
 * SLM-first parser with automatic deterministic fallback for low-RAM devices or when no quantized
 * model file is bundled yet. Strictly validates JSON against ParsedLabelDto.
 */
class HybridSlmLabelParser(
    private val llmAdapter: LocalLlmInferenceAdapter,
    private val deterministicFallback: DeterministicHybridLabelParser
) : LocalLabelParser {

    private val strictJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
        coerceInputValues = true
    }

    override val engineName: String
        get() = if (llmAdapter.isModelLoaded()) {
            "SLM (${llmAdapter.modelDisplayName}) + Guardrail"
        } else {
            deterministicFallback.engineName
        }

    override suspend fun parseLabel(rawLabelText: String): ParsedLabelDto? {
        val cleaned = rawLabelText.trim()
        if (cleaned.isEmpty()) return null

        if (llmAdapter.isModelLoaded()) {
            val rawResponse = runCatching {
                llmAdapter.generateJson(SLM_SYSTEM_PROMPT, cleaned)
            }.getOrNull()

            val extractedJson = rawResponse?.let(::extractFirstJsonObject)
            if (extractedJson != null) {
                val parsed = runCatching {
                    strictJson.decodeFromString<ParsedLabelDto>(extractedJson)
                }.getOrNull()
                if (parsed != null && parsed.productName.isNotBlank() && parsed.regularPrice > 0.0) {
                    return parsed
                }
            }
        }

        return deterministicFallback.parseLabel(cleaned)
    }

    companion object {
        private const val SLM_SYSTEM_PROMPT =
            """Extraia dados da etiqueta de gôndola brasileira e retorne APENAS JSON válido no formato:
{"product_name":"string curta","brand":"string ou null","net_quantity":500.0,"unit":"g|kg|ml|l|un","regular_price":18.90,"promo_price":null,"promo_condition":"none|wholesale_min_qty|loyalty_club","min_qty":1,"confidence":0.95}.
Nunca faça cálculos."""

        internal fun extractFirstJsonObject(text: String): String? {
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            return text.substring(start, end + 1)
        }
    }
}
