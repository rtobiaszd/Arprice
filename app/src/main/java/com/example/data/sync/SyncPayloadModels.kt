package com.example.data.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CollaborativePricePayload(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("generated_at_epoch_ms") val generatedAtEpochMs: Long,
    @SerialName("records") val records: List<AnonymousPricePoint>
)

@Serializable
data class AnonymousPricePoint(
    @SerialName("product_name") val productName: String,
    @SerialName("brand") val brand: String?,
    @SerialName("standard_unit") val standardUnit: String,
    @SerialName("package_size") val packageSize: Double,
    @SerialName("price_brl") val priceBrl: Double,
    @SerialName("unit_price_brl") val unitPriceBrl: Double,
    @SerialName("promo_type") val promoType: String,
    @SerialName("store_geohash") val storeGeohash: String,
    @SerialName("captured_at_epoch_ms") val capturedAtEpochMs: Long,
    @SerialName("source") val source: String
)
