package com.example.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ParsedLabelDto(
    @SerialName("product_name") val productName: String,
    @SerialName("brand") val brand: String? = null,
    @SerialName("net_quantity") val netQuantity: Double,
    @SerialName("unit") val unit: String,
    @SerialName("regular_price") val regularPrice: Double,
    @SerialName("promo_price") val promoPrice: Double? = null,
    @SerialName("promo_condition") val promoCondition: String = "none",
    @SerialName("min_qty") val minQty: Int = 1,
    @SerialName("confidence") val confidence: Double = 0.85
)
