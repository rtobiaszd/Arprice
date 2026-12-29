package com.example

import com.example.data.location.GeoMath
import com.example.data.location.GeohashEncoder
import com.example.data.location.GoogleMapsStoreMatcher
import com.example.data.preferences.GuardrailsConfig
import com.example.domain.calculator.GuardrailCheckResult
import com.example.domain.calculator.PriceGuardrails
import com.example.domain.calculator.ShelfCandidate
import com.example.domain.calculator.ShelfComparator
import com.example.domain.calculator.UnitPriceCalculator
import com.example.domain.model.HistoricalDelta
import com.example.domain.model.NormalizedBounds
import com.example.domain.model.NormalizedUnit
import com.example.domain.model.ParsedLabelDto
import com.example.domain.model.ShelfVerdict
import com.example.domain.nfce.NfceParser
import com.example.domain.slm.DeterministicHybridLabelParser
import com.example.vision.PriceTagAnalyzer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PricePipelineUnitTest {

    private val parser = DeterministicHybridLabelParser()
    private val nfceParser = NfceParser()

    @Test
    fun `deterministic parser extracts coffee label with promo`() = runTest {
        val raw = "CAFÉ PILÃO TRADICIONAL 500G DE R$ 21,90 POR R$ 16,50"
        val dto = parser.parseLabel(raw)

        assertNotNull(dto)
        requireNotNull(dto)
        assertEquals("Pilão", dto.brand)
        assertEquals(500.0, dto.netQuantity, 0.01)
        assertEquals("g", dto.unit)
        assertEquals(21.90, dto.regularPrice, 0.01)
        assertEquals(16.50, dto.promoPrice ?: 0.0, 0.01)
    }

    @Test
    fun `deterministic parser computes leve 3 pague 2 promo condition`() = runTest {
        val raw = "CERVEJA HEINEKEN 350ML R$ 6,00 LEVE 3 PAGUE 2"
        val dto = parser.parseLabel(raw)

        assertNotNull(dto)
        requireNotNull(dto)
        assertEquals("wholesale_min_qty", dto.promoCondition)
        assertEquals(3, dto.minQty)
        assertEquals(4.00, dto.promoPrice ?: 0.0, 0.01)
    }

    @Test
    fun `unit price calculator converts grams and ml accurately and flags fake promo`() {
        val realPromo = ParsedLabelDto(
            productName = "Café Pilão",
            brand = "Pilão",
            netQuantity = 500.0,
            unit = "g",
            regularPrice = 20.00,
            promoPrice = 15.00
        )
        val calc = UnitPriceCalculator.calculate(realPromo)
        assertEquals(NormalizedUnit.KG, calc.standardUnit)
        assertEquals(0.5, calc.standardQuantity, 0.001)
        assertEquals(40.00, calc.regularUnitPrice, 0.01)
        assertEquals(30.00, calc.effectiveUnitPrice, 0.01)
        assertFalse(calc.isFakePromo)

        val fakePromo = ParsedLabelDto(
            productName = "Sabão em Pó",
            brand = "Omo",
            netQuantity = 800.0,
            unit = "g",
            regularPrice = 15.00,
            promoPrice = 14.80, // < 3% discount
            promoCondition = "loyalty_club"
        )
        val fakeCalc = UnitPriceCalculator.calculate(fakePromo)
        assertTrue(fakeCalc.isFakePromo)
    }

    @Test
    fun `guardrails reject out of range prices and flag 60 percent outlier`() {
        val implausible = ParsedLabelDto(
            productName = "Erro OCR",
            netQuantity = 1.0,
            unit = "kg",
            regularPrice = 0.02
        )
        val resLow = PriceGuardrails.evaluate(
            parsed = implausible,
            unitPriceResult = UnitPriceCalculator.calculate(implausible),
            historicalDelta = null,
            config = GuardrailsConfig(),
            rawText = "0,02"
        )
        assertTrue(resLow.isRejected)

        val outlier = ParsedLabelDto(
            productName = "Arroz Tio João",
            netQuantity = 5.0,
            unit = "kg",
            regularPrice = 60.00 // R$ 12/kg vs historical median R$ 6/kg (+100%)
        )
        val resOutlier = PriceGuardrails.evaluate(
            parsed = outlier,
            unitPriceResult = UnitPriceCalculator.calculate(outlier),
            historicalDelta = HistoricalDelta(
                medianUnitPrice = 6.00,
                deltaPercentVsLast = 100.0,
                deltaLabel = "+100%",
                isThirtyDayLow = false
            ),
            config = GuardrailsConfig(forbiddenKeywords = listOf("açúcar")),
            rawText = "Arroz Tio João 5kg R$ 60,00"
        )
        assertFalse(resOutlier.isRejected)
        assertTrue(resOutlier.needsConfirmation)
    }

    @Test
    fun `shelf comparator marks cheapest unit price green and costlier trap red`() {
        val p1 = ParsedLabelDto("Arroz Camil 5kg", "Camil", 5.0, "kg", 25.00) // R$ 5/kg
        val p2 = ParsedLabelDto("Arroz Camil 1kg", "Camil", 1.0, "kg", 7.50)  // R$ 7.50/kg

        val c1 = ShelfCandidate(
            trackingId = "1",
            rawText = "",
            parsed = p1,
            unitPriceResult = UnitPriceCalculator.calculate(p1),
            guardrail = GuardrailCheckResult(isRejected = false),
            historicalDelta = null,
            bounds = NormalizedBounds(0.1f, 0.1f, 0.4f, 0.3f)
        )
        val c2 = ShelfCandidate(
            trackingId = "2",
            rawText = "",
            parsed = p2,
            unitPriceResult = UnitPriceCalculator.calculate(p2),
            guardrail = GuardrailCheckResult(isRejected = false),
            historicalDelta = null,
            bounds = NormalizedBounds(0.5f, 0.1f, 0.8f, 0.3f)
        )

        val evaluated = ShelfComparator.compare(listOf(c1, c2))
        assertEquals(ShelfVerdict.BEST_VALUE, evaluated[0].verdict)
        assertEquals(ShelfVerdict.TRAP_OR_EXPENSIVE, evaluated[1].verdict)
    }

    @Test
    fun `input guardrail rejects non price text and accepts price tags`() {
        assertFalse(PriceTagAnalyzer.passesInputGuardrail("CORREDOR BEBIDAS"))
        assertTrue(PriceTagAnalyzer.passesInputGuardrail("R$ 12,90"))
        assertTrue(PriceTagAnalyzer.passesInputGuardrail("500g"))
    }

    @Test
    fun `geohash encoder produces consistent 7-char ~150m hash`() {
        val h1 = GeohashEncoder.encode(-23.55052, -46.633308, precision = 7)
        val h2 = GeohashEncoder.encode(-23.55055, -46.633320, precision = 7)
        assertEquals(7, h1.length)
        assertEquals(h1, h2)
    }

    @Test
    fun `nfce parser extracts xml and plain text receipts`() {
        val xml = """
            <nfeProc><NFe><infNFe>
              <emit><xNome>SUPERMERCADO CENTRAL</xNome></emit>
              <det nItem="1"><prod><xProd>ARROZ BRANCO 5KG</xProd><qCom>1.0000</qCom><uCom>UN</uCom><vUnCom>27.90</vUnCom><vProd>27.90</vProd></prod></det>
              <det nItem="2"><prod><xProd>LEITE INTEGRAL 1L</xProd><qCom>6.0000</qCom><uCom>UN</uCom><vUnCom>4.89</vUnCom><vProd>29.34</vProd></prod></det>
            </infNFe></NFe></nfeProc>
        """.trimIndent()

        val result = nfceParser.parseNfceXml(xml, sourceUrl = null)
        assertEquals("SUPERMERCADO CENTRAL", result.storeName)
        assertEquals(2, result.items.size)
        assertEquals(57.24, result.totalAmount, 0.01)
    }

    @Test
    fun `google maps store matcher parses places json and selects closest retail commerce`() {
        val sampleJson = """
            {
              "places": [
                {
                  "id": "place_far",
                  "displayName": { "text": "Loja Genérica" },
                  "formattedAddress": "Rua B, 200",
                  "location": { "latitude": -23.5515, "longitude": -46.6333 },
                  "primaryType": "store",
                  "types": ["store"]
                },
                {
                  "id": "place_supermarket",
                  "displayName": { "text": "Pão de Açúcar Jardins" },
                  "formattedAddress": "Av. Paulista, 1000",
                  "location": { "latitude": -23.5506, "longitude": -46.6334 },
                  "primaryType": "supermarket",
                  "types": ["supermarket", "grocery_store"]
                }
              ]
            }
        """.trimIndent()

        val matcher = GoogleMapsStoreMatcher(apiKeyProvider = { "test_key" })
        val matched = matcher.parseNearbyPlacesJson(sampleJson, -23.5505, -46.6333)
        assertNotNull(matched)
        requireNotNull(matched)
        assertEquals("place_supermarket", matched.placeId)
        assertEquals("Pão de Açúcar Jardins", matched.name)
        assertEquals("Supermercado", matched.category)
        assertEquals("Av. Paulista, 1000", matched.address)
        assertTrue(matched.distanceMeters < 25.0)
        assertTrue(GeoMath.haversineMeters(-23.5505, -46.6333, -23.5515, -46.6333) > 90.0)
    }
}
