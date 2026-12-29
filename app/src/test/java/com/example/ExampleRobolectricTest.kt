package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.entity.PriceRecordEntity
import com.example.data.local.entity.PriceSource
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.PromoType
import com.example.data.local.entity.StoreEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ExampleRobolectricTest {

    private lateinit var database: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `app name matches Precos ao Vivo`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Preços ao Vivo", appName)
    }

    @Test
    fun `room stores products and price records query correctly`() = runTest {
        val storeId = database.storeDao().insert(
            StoreEntity(
                name = "Mercado Central",
                latitude = -23.5505,
                longitude = -46.6333,
                geohash = "6gyf4bf"
            )
        )
        val productId = database.productDao().insert(
            ProductEntity(
                normalizedName = "Café Pilão 500g",
                brand = "Pilão",
                category = "Mercearia",
                standardUnit = "kg",
                packageSize = 0.5
            )
        )
        database.priceRecordDao().insert(
            PriceRecordEntity(
                productId = productId,
                storeId = storeId,
                price = 16.50,
                unitPrice = 33.00,
                promoType = PromoType.DIRECT_DISCOUNT.name,
                source = PriceSource.CAMERA_OCR.name
            )
        )

        val records = database.priceRecordDao().observeAllRecordsWithDetails().first()
        assertEquals(1, records.size)
        assertEquals("Café Pilão 500g", records.first().productName)
        assertEquals(33.00, records.first().unitPrice, 0.01)
        assertEquals("Mercado Central", records.first().storeName)
    }
}
