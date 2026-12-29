package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun storeDao(): StoreDao
    abstract fun productDao(): ProductDao
    abstract fun priceRecordDao(): PriceRecordDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_stores_geohash`")
                db.execSQL("ALTER TABLE `stores` ADD COLUMN `googlePlaceId` TEXT")
                db.execSQL("ALTER TABLE `stores` ADD COLUMN `address` TEXT")
                db.execSQL("ALTER TABLE `stores` ADD COLUMN `category` TEXT")
                db.execSQL("ALTER TABLE `stores` ADD COLUMN `isAutoMatched` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_stores_geohash` ON `stores` (`geohash`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_stores_googlePlaceId` ON `stores` (`googlePlaceId`)")
            }
        }
    }
}
