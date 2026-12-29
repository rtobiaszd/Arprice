package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.ProductEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY normalizedName ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE LOWER(normalizedName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(COALESCE(brand, '')) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(category) LIKE '%' || LOWER(:query) || '%'
        ORDER BY normalizedName ASC
        """
    )
    fun searchProducts(query: String): Flow<List<ProductEntity>>

    @Query(
        """
        SELECT * FROM products
        WHERE LOWER(normalizedName) = LOWER(:normalizedName)
          AND standardUnit = :standardUnit
          AND ABS(packageSize - :packageSize) < 0.01
        LIMIT 1
        """
    )
    suspend fun findExact(
        normalizedName: String,
        standardUnit: String,
        packageSize: Double
    ): ProductEntity?

    @Query(
        """
        SELECT * FROM products
        WHERE LOWER(normalizedName) LIKE '%' || LOWER(:token) || '%'
          AND standardUnit = :standardUnit
        LIMIT 10
        """
    )
    suspend fun findSimilar(token: String, standardUnit: String): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(product: ProductEntity): Long
}
