package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.StoreEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StoreDao {
    @Query("SELECT * FROM stores ORDER BY lastVisitedAt DESC")
    fun observeAllStores(): Flow<List<StoreEntity>>

    @Query("SELECT * FROM stores ORDER BY lastVisitedAt DESC")
    suspend fun getAllStoresList(): List<StoreEntity>

    @Query("SELECT * FROM stores WHERE googlePlaceId = :placeId LIMIT 1")
    suspend fun getByGooglePlaceId(placeId: String): StoreEntity?

    @Query("SELECT * FROM stores WHERE geohash = :geohash ORDER BY isAutoMatched DESC, lastVisitedAt DESC LIMIT 1")
    suspend fun getByGeohash(geohash: String): StoreEntity?

    @Query("SELECT * FROM stores WHERE geohash = :geohash AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByGeohashAndName(geohash: String, name: String): StoreEntity?

    @Query("SELECT * FROM stores WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): StoreEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(store: StoreEntity): Long

    @Update
    suspend fun update(store: StoreEntity)

    @Query("UPDATE stores SET lastVisitedAt = :timestamp, name = :name WHERE id = :id")
    suspend fun touchStore(id: Long, name: String, timestamp: Long)

    @Query(
        """
        UPDATE stores
        SET name = :name,
            latitude = :latitude,
            longitude = :longitude,
            geohash = :geohash,
            googlePlaceId = :googlePlaceId,
            address = :address,
            category = :category,
            isAutoMatched = :isAutoMatched,
            lastVisitedAt = :timestamp
        WHERE id = :id
        """
    )
    suspend fun touchStoreDetails(
        id: Long,
        name: String,
        latitude: Double,
        longitude: Double,
        geohash: String,
        googlePlaceId: String?,
        address: String?,
        category: String?,
        isAutoMatched: Boolean,
        timestamp: Long
    )
}
