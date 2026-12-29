package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PriceSource {
    CAMERA_OCR,
    NFCE_QR,
    MANUAL
}

enum class SyncStatus {
    PENDING,
    SYNCED
}

enum class PromoType {
    NONE,
    WHOLESALE_MIN_QTY,
    LOYALTY_CLUB,
    DIRECT_DISCOUNT
}

@Entity(
    tableName = "price_records",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StoreEntity::class,
            parentColumns = ["id"],
            childColumns = ["storeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["storeId"]),
        Index(value = ["timestamp"]),
        Index(value = ["syncStatus"])
    ]
)
data class PriceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long,
    val storeId: Long,
    val price: Double,
    val unitPrice: Double,
    val promoType: String,
    val source: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isVerified: Boolean = true,
    val syncStatus: String = SyncStatus.PENDING.name
)
