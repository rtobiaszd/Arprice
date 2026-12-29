package com.example.domain.slm

import com.example.domain.model.ParsedLabelDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Ultra-fast 100% offline deterministic hybrid parser (Regex + retail heuristics).
 * Handles Brazilian supermarket shelf tags (R$ 18,90, 500g, 1,5L, 12x350ml, Leve 3 Pague 2,
 * Clube/Fidelidade, Atacado a partir de X un) and guarantees strict ParsedLabelDto schema output.
 */
class DeterministicHybridLabelParser : LocalLabelParser {

    override val engineName: String = "Parser Híbrido Determinístico (Offline)"

    private val schemaJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val priceRegex = Regex(
        """(?:R\$\s*)?(\d{1,4}(?:\.\d{3})*,\d{2})""",
        RegexOption.IGNORE_CASE
    )
    private val dotPriceRegex = Regex(
        """R\$\s*(\d{1,4}\.\d{2})\b""",
        RegexOption.IGNORE_CASE
    )
    private val multiPackRegex = Regex(
        """(\d{1,3})\s*[xX]\s*(\d+(?:[.,]\d+)?)\s*(kg|g|gr|ml|l|lt|un|und)\b""",
        RegexOption.IGNORE_CASE
    )
    private val measureRegex = Regex(
        """(\d+(?:[.,]\d+)?)\s*(kg|quilo|g|gr|gramas|ml|l|lt|litros?|un|und|unid(?:ade)?s?|caps|rolos?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val levePagueRegex = Regex(
        """leve\s+(\d{1,2})\s+pague\s+(\d{1,2})""",
        RegexOption.IGNORE_CASE
    )
    private val minQtyRegex = Regex(
        """(?:a\s+partir\s+de|min\.?|atacado|acima\s+de)\s*(\d{1,2})\s*(?:un|und|unid|pç|pct)?""",
        RegexOption.IGNORE_CASE
    )
    private val loyaltyRegex = Regex(
        """\b(clube|fidelidade|app|cart[aã]o\s+loja|cliente\s+mais|meu\s+desconto)\b""",
        RegexOption.IGNORE_CASE
    )

    private val knownBrands = listOf(
        "Nestlé", "Nestle", "Sadia", "Perdigão", "Seara", "Tio João", "Camil", "Kicaldo",
        "Italac", "Piracanjuba", "Parmalat", "Elegê", "Ninho", "Molico", "Pilão", "Melitta",
        "3 Corações", "Nescafé", "Coca-Cola", "Guaraná Antarctica", "Pepsi", "Heineken",
        "Brahma", "Skol", "Stella Artois", "Amstel", "Spaten", "Omo", "Ariel", "Ypê",
        "Brilhante", "Confort", "Downy", "Veja", "Colgate", "Oral-B", "Dove", "Rexona",
        "Soya", "Liza", "Gallo", "Andorinha", "Borges", "Barilla", "Renata", "Adria",
        "Bauducco", "Oreo", "Lacta", "Garoto", "Heinz", "Hellmann's", "Quero", "Fugini"
    )

    override suspend fun parseLabel(rawLabelText: String): ParsedLabelDto? {
        val normalizedInput = rawLabelText
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalizedInput.length < 4) return null

        val extractedPrices = extractPrices(normalizedInput)
        if (extractedPrices.isEmpty()) return null

        val sortedUnique = extractedPrices.distinct().sortedDescending()
        val regularPrice: Double
        var promoPrice: Double? = null

        if (sortedUnique.size >= 2) {
            regularPrice = sortedUnique.first()
            val candidatePromo = sortedUnique[1]
            if (candidatePromo > 0.0 && candidatePromo < regularPrice) {
                promoPrice = candidatePromo
            }
        } else {
            regularPrice = sortedUnique.first()
        }

        // Check Leve X Pague Y (e.g. Leve 3 Pague 2)
        var promoCondition = "none"
        var minQty = 1

        val levePagueMatch = levePagueRegex.find(normalizedInput)
        if (levePagueMatch != null) {
            val take = levePagueMatch.groupValues[1].toIntOrNull() ?: 1
            val pay = levePagueMatch.groupValues[2].toIntOrNull() ?: take
            if (take > pay && pay > 0) {
                promoCondition = "wholesale_min_qty"
                minQty = take
                // Effective per-pack price under Leve X Pague Y
                promoPrice = (regularPrice * pay) / take
            }
        } else {
            val minQtyMatch = minQtyRegex.find(normalizedInput)
            if (minQtyMatch != null) {
                val qty = minQtyMatch.groupValues[1].toIntOrNull() ?: 1
                if (qty > 1) {
                    promoCondition = "wholesale_min_qty"
                    minQty = qty
                }
            } else if (loyaltyRegex.containsMatchIn(normalizedInput)) {
                promoCondition = "loyalty_club"
            }
        }

        val (netQuantity, unit) = extractMeasure(normalizedInput)
        val brand = detectBrand(normalizedInput)
        val productName = cleanProductName(normalizedInput, brand)

        if (productName.isBlank()) return null

        val confidence = computeConfidence(
            hasBrand = brand != null,
            hasMeasure = unit != "un" || netQuantity != 1.0,
            priceCount = extractedPrices.size,
            nameLength = productName.length
        )

        val dto = ParsedLabelDto(
            productName = productName,
            brand = brand,
            netQuantity = netQuantity,
            unit = unit,
            regularPrice = regularPrice,
            promoPrice = promoPrice,
            promoCondition = promoCondition,
            minQty = minQty,
            confidence = confidence
        )

        // Guarantee strict JSON contract round-trip
        val jsonPayload = schemaJson.encodeToString(dto)
        return schemaJson.decodeFromString<ParsedLabelDto>(jsonPayload)
    }

    private fun extractPrices(text: String): List<Double> {
        val commaPrices = priceRegex.findAll(text).mapNotNull { match ->
            val raw = match.groupValues[1].replace(".", "").replace(",", ".")
            raw.toDoubleOrNull()?.takeIf { it in 0.05..50000.0 }
        }.toList()

        if (commaPrices.isNotEmpty()) return commaPrices

        return dotPriceRegex.findAll(text).mapNotNull { match ->
            match.groupValues[1].toDoubleOrNull()?.takeIf { it in 0.05..50000.0 }
        }.toList()
    }

    private fun extractMeasure(text: String): Pair<Double, String> {
        val multi = multiPackRegex.find(text)
        if (multi != null) {
            val count = multi.groupValues[1].toDoubleOrNull() ?: 1.0
            val size = multi.groupValues[2].replace(",", ".").toDoubleOrNull() ?: 1.0
            val unit = normalizeRawUnit(multi.groupValues[3])
            return (count * size) to unit
        }

        val single = measureRegex.find(text)
        if (single != null) {
            val qty = single.groupValues[1].replace(",", ".").toDoubleOrNull() ?: 1.0
            val unit = normalizeRawUnit(single.groupValues[2])
            if (qty > 0.0) return qty to unit
        }

        return 1.0 to "un"
    }

    private fun normalizeRawUnit(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
        "kg", "quilo" -> "kg"
        "g", "gr", "gramas" -> "g"
        "l", "lt", "litro", "litros" -> "l"
        "ml" -> "ml"
        else -> "un"
    }

    private fun detectBrand(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        return knownBrands.firstOrNull { brand ->
            lower.contains(brand.lowercase(Locale.ROOT))
        }
    }

    private fun cleanProductName(text: String, brand: String?): String {
        var cleaned = text
            .replace(priceRegex, " ")
            .replace(dotPriceRegex, " ")
            .replace(Regex("""\bR\$\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(por|de|atacado|varejo|oferta|promo[cç][aã]o|clube|fidelidade|a partir de|leve \d+ pague \d+)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[^\p{L}\p{N}\s.,-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (brand != null && cleaned.length > brand.length + 4) {
            // Keep brand visible or trim redundant noise
            cleaned = cleaned.trim()
        }

        val words = cleaned.split(" ").filter { it.length > 1 || it.all(Char::isDigit) }
        val condensed = words.take(6).joinToString(" ").trim()
        return condensed.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }

    private fun computeConfidence(
        hasBrand: Boolean,
        hasMeasure: Boolean,
        priceCount: Int,
        nameLength: Int
    ): Double {
        var score = 0.62
        if (hasMeasure) score += 0.16
        if (hasBrand) score += 0.08
        if (priceCount >= 1) score += 0.06
        if (nameLength >= 6) score += 0.06
        return score.coerceIn(0.45, 0.98)
    }
}
