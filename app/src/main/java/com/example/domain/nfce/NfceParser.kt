package com.example.domain.nfce

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class NfceLineItem(
    val name: String,
    val quantity: Double,
    val unit: String,
    val unitPrice: Double,
    val totalPrice: Double
)

data class NfceReceiptResult(
    val sourceUrl: String?,
    val accessKey: String?,
    val storeName: String?,
    val items: List<NfceLineItem>,
    val totalAmount: Double
)

/**
 * Parses Brazilian NFC-e QR Code URLs (SEFAZ portals), XML documents (<nfeProc>/<det>/<prod>),
 * HTML receipt tables, and pasted plain-text receipt blocks.
 */
class NfceParser(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    fun isNfceQrPayload(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        return lower.startsWith("http") && (
            lower.contains("nfce") ||
                lower.contains("sefaz") ||
                lower.contains("fazenda") ||
                lower.contains("chnfe") ||
                lower.contains("?p=")
            )
    }

    fun extractAccessKey(raw: String): String? {
        val keyRegex = Regex("""(\d{44})""")
        return keyRegex.find(raw)?.groupValues?.get(1)
    }

    suspend fun fetchAndParse(input: String): Result<NfceReceiptResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = input.trim()
            require(trimmed.isNotEmpty()) { "Informe a URL do QR Code ou o texto/XML da NFC-e." }

            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                val request = Request.Builder()
                    .url(trimmed)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) PrecosAoVivo/1.0")
                    .build()

                val body = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("SEFAZ retornou HTTP ${response.code}")
                    }
                    response.body?.string().orEmpty()
                }
                if (body.isBlank()) {
                    throw IllegalStateException("Resposta vazia do portal SEFAZ")
                }

                val parsed = if (body.contains("<det") && body.contains("<prod")) {
                    parseNfceXml(body, sourceUrl = trimmed)
                } else {
                    parseNfceHtml(body, sourceUrl = trimmed)
                }

                if (parsed.items.isEmpty()) {
                    throw IllegalStateException("Nenhum item encontrado no HTML/XML da NFC-e")
                }
                parsed
            } else if (trimmed.contains("<det") && trimmed.contains("<prod")) {
                parseNfceXml(trimmed, sourceUrl = null)
            } else {
                parsePlainTextReceipt(trimmed)
            }
        }
    }

    fun parseNfceHtml(html: String, sourceUrl: String?): NfceReceiptResult {
        val storeMatch = Regex(
            """class=["']txtTopo["'][^>]*>(.*?)<""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        ).find(html)
        val storeName = storeMatch?.groupValues?.get(1)?.let(::stripHtml)

        val items = mutableListOf<NfceLineItem>()

        // Standard SEFAZ NFC-e layout (SVRS, SP, MG, RJ, PR, RS, BA, etc.)
        val rowRegex = Regex(
            """<tr[^>]*id=["']Item[^"']*["'][^>]*>(.*?)</tr>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        for (row in rowRegex.findAll(html)) {
            val block = row.groupValues[1]
            val title = Regex("""class=["']txtTit["'][^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)?.let(::stripHtml) ?: continue

            val qtyRaw = Regex("""class=["']Rqtd["'][^>]*>.*?</strong>\s*([\d.,]+)""", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)
                ?.let(::parsePtBrNumber) ?: 1.0

            val unitRaw = Regex("""class=["']RUN["'][^>]*>.*?</strong>\s*([A-Za-z]+)""", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)?.lowercase() ?: "un"

            val unitPriceRaw = Regex("""class=["']RvlUnit["'][^>]*>.*?</strong>\s*([\d.,]+)""", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)
                ?.let(::parsePtBrNumber)

            val totalRaw = Regex("""class=["']valor["'][^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
                .find(block)?.groupValues?.get(1)
                ?.let(::stripHtml)
                ?.let(::parsePtBrNumber)

            val finalTotal = totalRaw ?: ((unitPriceRaw ?: 0.0) * qtyRaw)
            val finalUnitPrice = unitPriceRaw ?: if (qtyRaw > 0.0) finalTotal / qtyRaw else finalTotal

            if (finalTotal > 0.0) {
                items += NfceLineItem(
                    name = normalizeTitle(title),
                    quantity = qtyRaw,
                    unit = normalizeNfceUnit(unitRaw),
                    unitPrice = finalUnitPrice,
                    totalPrice = finalTotal
                )
            }
        }

        val totalAmount = items.sumOf { it.totalPrice }
        return NfceReceiptResult(
            sourceUrl = sourceUrl,
            accessKey = sourceUrl?.let(::extractAccessKey),
            storeName = storeName,
            items = items,
            totalAmount = totalAmount
        )
    }

    fun parseNfceXml(xml: String, sourceUrl: String?): NfceReceiptResult {
        val storeName = Regex("""<emit>.*?<xNome>(.*?)</xNome>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.get(1)?.trim()

        val items = mutableListOf<NfceLineItem>()
        val detRegex = Regex("""<det[^>]*>(.*?)</det>""", RegexOption.DOT_MATCHES_ALL)

        for (det in detRegex.findAll(xml)) {
            val prod = det.groupValues[1]
            val name = tagValue(prod, "xProd") ?: continue
            val qty = tagValue(prod, "qCom")?.toDoubleOrNull() ?: 1.0
            val unit = tagValue(prod, "uCom")?.lowercase() ?: "un"
            val unitPrice = tagValue(prod, "vUnCom")?.toDoubleOrNull() ?: 0.0
            val total = tagValue(prod, "vProd")?.toDoubleOrNull() ?: (unitPrice * qty)

            if (total > 0.0) {
                items += NfceLineItem(
                    name = normalizeTitle(name),
                    quantity = qty,
                    unit = normalizeNfceUnit(unit),
                    unitPrice = unitPrice,
                    totalPrice = total
                )
            }
        }

        return NfceReceiptResult(
            sourceUrl = sourceUrl,
            accessKey = extractAccessKey(xml) ?: sourceUrl?.let(::extractAccessKey),
            storeName = storeName,
            items = items,
            totalAmount = items.sumOf { it.totalPrice }
        )
    }

    fun parsePlainTextReceipt(text: String): NfceReceiptResult {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val items = mutableListOf<NfceLineItem>()
        val lineRegex = Regex("""^(.+?)\s+(\d+(?:[.,]\d+)?)\s*(kg|g|ml|l|un)?\s+(?:R\$\s*)?(\d+(?:[.,]\d{2}))$""", RegexOption.IGNORE_CASE)
        val simpleLineRegex = Regex("""^(.+?)\s+(?:R\$\s*)?(\d+[.,]\d{2})$""", RegexOption.IGNORE_CASE)

        for (line in lines) {
            val m1 = lineRegex.find(line)
            if (m1 != null) {
                val name = normalizeTitle(m1.groupValues[1])
                val qty = parsePtBrNumber(m1.groupValues[2]) ?: 1.0
                val unit = normalizeNfceUnit(m1.groupValues[3].ifBlank { "un" })
                val total = parsePtBrNumber(m1.groupValues[4]) ?: continue
                items += NfceLineItem(
                    name = name,
                    quantity = qty,
                    unit = unit,
                    unitPrice = if (qty > 0.0) total / qty else total,
                    totalPrice = total
                )
                continue
            }

            val m2 = simpleLineRegex.find(line)
            if (m2 != null) {
                val name = normalizeTitle(m2.groupValues[1])
                val total = parsePtBrNumber(m2.groupValues[2]) ?: continue
                items += NfceLineItem(
                    name = name,
                    quantity = 1.0,
                    unit = "un",
                    unitPrice = total,
                    totalPrice = total
                )
            }
        }

        return NfceReceiptResult(
            sourceUrl = null,
            accessKey = extractAccessKey(text),
            storeName = null,
            items = items,
            totalAmount = items.sumOf { it.totalPrice }
        )
    }

    private fun tagValue(block: String, tag: String): String? =
        Regex("""<$tag>(.*?)</$tag>""", RegexOption.DOT_MATCHES_ALL)
            .find(block)?.groupValues?.get(1)?.trim()

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun parsePtBrNumber(raw: String): Double? {
        val cleaned = raw.trim().replace("R$", "", ignoreCase = true).trim()
        return if (cleaned.contains(",")) {
            cleaned.replace(".", "").replace(",", ".").toDoubleOrNull()
        } else {
            cleaned.toDoubleOrNull()
        }
    }

    private fun normalizeNfceUnit(raw: String): String = when (raw.trim().lowercase()) {
        "kg", "k" -> "kg"
        "g", "gr" -> "g"
        "l", "lt" -> "l"
        "ml" -> "ml"
        else -> "un"
    }

    private fun normalizeTitle(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()
            .split(" ")
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.uppercase() else it.toString() }
            }
}
