package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.data.local.dao.PriceRecordDao
import com.example.data.local.dao.ProductDao
import com.example.data.local.dao.StoreDao
import com.example.data.local.entity.PriceRecordEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.StoreEntity

@Database(
    entities = [
        StoreEntity::class,
        ProductEntity::class,
        PriceRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun storeDao(): StoreDao
    abstract fun productDao(): ProductDao
    abstract fun priceRecordDao(): PriceRecordDao
}
