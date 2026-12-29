package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.PriceRecordEntity
import kotlinx.coroutines.flow.Flow

data class PriceRecordWithDetails(
    val recordId: Long,
    val productId: Long,
    val productName: String,
    val brand: String?,
    val category: String,
    val standardUnit: String,
    val packageSize: Double,
    val storeId: Long,
    val storeName: String,
    val storeGeohash: String,
    val storeAddress: String?,
    val storePlaceId: String?,
    val storeIsAutoMatched: Boolean,
    val price: Double,
    val unitPrice: Double,
    val promoType: String,
    val source: String,
    val timestamp: Long,
    val isVerified: Boolean,
    val syncStatus: String
)

@Dao
interface PriceRecordDao {
    @Query(
        """
        SELECT
            pr.id AS recordId,
            p.id AS productId,
            p.normalizedName AS productName,
            p.brand AS brand,
            p.category AS category,
            p.standardUnit AS standardUnit,
            p.packageSize AS packageSize,
            s.id AS storeId,
            s.name AS storeName,
            s.geohash AS storeGeohash,
            s.address AS storeAddress,
            s.googlePlaceId AS storePlaceId,
            s.isAutoMatched AS storeIsAutoMatched,
            pr.price AS price,
            pr.unitPrice AS unitPrice,
            pr.promoType AS promoType,
            pr.source AS source,
            pr.timestamp AS timestamp,
            pr.isVerified AS isVerified,
            pr.syncStatus AS syncStatus
        FROM price_records pr
        INNER JOIN products p ON pr.productId = p.id
        INNER JOIN stores s ON pr.storeId = s.id
        ORDER BY pr.timestamp DESC
        """
    )
    fun observeAllRecordsWithDetails(): Flow<List<PriceRecordWithDetails>>

    @Query(
        """
        SELECT
            pr.id AS recordId,
            p.id AS productId,
            p.normalizedName AS productName,
            p.brand AS brand,
            p.category AS category,
            p.standardUnit AS standardUnit,
            p.packageSize AS packageSize,
            s.id AS storeId,
            s.name AS storeName,
            s.geohash AS storeGeohash,
            s.address AS storeAddress,
            s.googlePlaceId AS storePlaceId,
            s.isAutoMatched AS storeIsAutoMatched,
            pr.price AS price,
            pr.unitPrice AS unitPrice,
            pr.promoType AS promoType,
            pr.source AS source,
            pr.timestamp AS timestamp,
            pr.isVerified AS isVerified,
            pr.syncStatus AS syncStatus
        FROM price_records pr
        INNER JOIN products p ON pr.productId = p.id
        INNER JOIN stores s ON pr.storeId = s.id
        WHERE pr.productId = :productId
        ORDER BY pr.timestamp ASC
        """
    )
    fun observeHistoryForProduct(productId: Long): Flow<List<PriceRecordWithDetails>>

    @Query(
        """
        SELECT pr.* FROM price_records pr
        INNER JOIN products p ON pr.productId = p.id
        WHERE LOWER(p.normalizedName) = LOWER(:normalizedName)
          AND p.standardUnit = :standardUnit
          AND pr.timestamp >= :sinceTimestamp
          AND pr.isVerified = 1
        ORDER BY pr.timestamp DESC
        """
    )
    suspend fun getRecentVerifiedForProductName(
        normalizedName: String,
        standardUnit: String,
        sinceTimestamp: Long
    ): List<PriceRecordEntity>

    @Query(
        """
        SELECT pr.* FROM price_records pr
        WHERE pr.productId = :productId
          AND pr.storeId = :storeId
          AND pr.timestamp >= :sinceTimestamp
        ORDER BY pr.timestamp DESC
        LIMIT 1
        """
    )
    suspend fun getRecentAtStoreId(
        productId: Long,
        storeId: Long,
        sinceTimestamp: Long
    ): PriceRecordEntity?

    @Query(
        """
        SELECT pr.* FROM price_records pr
        INNER JOIN stores s ON pr.storeId = s.id
        WHERE pr.productId = :productId
          AND s.geohash = :geohash
          AND pr.timestamp >= :sinceTimestamp
        ORDER BY pr.timestamp DESC
        LIMIT 1
        """
    )
    suspend fun getRecentAtStoreGeohash(
        productId: Long,
        geohash: String,
        sinceTimestamp: Long
    ): PriceRecordEntity?

    @Query(
        """
        SELECT pr.* FROM price_records pr
        WHERE pr.productId = :productId
          AND pr.isVerified = 1
        ORDER BY pr.timestamp DESC
        LIMIT 1
        """
    )
    suspend fun getLatestVerifiedForProduct(productId: Long): PriceRecordEntity?

    @Query("SELECT COUNT(*) FROM price_records WHERE syncStatus = 'PENDING' AND isVerified = 1")
    fun observePendingSyncCount(): Flow<Int>

    @Query(
        """
        SELECT
            pr.id AS recordId,
            p.id AS productId,
            p.normalizedName AS productName,
            p.brand AS brand,
            p.category AS category,
            p.standardUnit AS standardUnit,
            p.packageSize AS packageSize,
            s.id AS storeId,
            s.name AS storeName,
            s.geohash AS storeGeohash,
            s.address AS storeAddress,
            s.googlePlaceId AS storePlaceId,
            s.isAutoMatched AS storeIsAutoMatched,
            pr.price AS price,
            pr.unitPrice AS unitPrice,
            pr.promoType AS promoType,
            pr.source AS source,
            pr.timestamp AS timestamp,
            pr.isVerified AS isVerified,
            pr.syncStatus AS syncStatus
        FROM price_records pr
        INNER JOIN products p ON pr.productId = p.id
        INNER JOIN stores s ON pr.storeId = s.id
        WHERE pr.syncStatus = 'PENDING' AND pr.isVerified = 1
        ORDER BY pr.timestamp ASC
        LIMIT 100
        """
    )
    suspend fun getPendingVerifiedRecords(): List<PriceRecordWithDetails>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: PriceRecordEntity): Long

    @Query("UPDATE price_records SET isVerified = 1 WHERE id = :recordId")
    suspend fun markVerified(recordId: Long)

    @Query("UPDATE price_records SET syncStatus = 'SYNCED' WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>)
}
