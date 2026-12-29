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
import com.example.data.location.GeoSnapshot
import com.example.data.location.GooglePlacesMatchOutcome
import com.example.data.location.LocationProvider
import com.example.data.location.MatchedGooglePlace
import com.example.data.location.StorePlaceMatcher
import com.example.data.preferences.GuardrailsPreferences
import com.example.data.repository.PriceTrackerRepository
import com.example.data.repository.TagPipelineInput
import com.example.domain.model.NormalizedBounds
import com.example.domain.model.ParsedLabelDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `repository auto inserts google maps store on gps match and links product price`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeMatcher = object : StorePlaceMatcher {
            override suspend fun findNearestCommerce(
                latitude: Double,
                longitude: Double,
                forceRefresh: Boolean
            ): GooglePlacesMatchOutcome = GooglePlacesMatchOutcome.Matched(
                MatchedGooglePlace(
                    placeId = "ChIJ_CARREFOUR_SP_01",
                    name = "Carrefour Express Paulista",
                    address = "Av. Paulista, 1471 - São Paulo",
                    category = "Supermercado",
                    latitude = -23.5614,
                    longitude = -46.6559,
                    distanceMeters = 18.0
                )
            )
        }

        val repository = PriceTrackerRepository(
            context = context,
            storeDao = database.storeDao(),
            productDao = database.productDao(),
            priceRecordDao = database.priceRecordDao(),
            preferences = GuardrailsPreferences(context),
            locationProvider = LocationProvider(context),
            storePlaceMatcher = fakeMatcher,
            locationFetcher = {
                GeoSnapshot(
                    latitude = -23.56145,
                    longitude = -46.65592,
                    geohash = "6gycfq4",
                    hasGpsFix = true,
                    accuracyMeters = 12f,
                    isPrecise = true
                )
            }
        )

        val evaluated = repository.evaluateAndPersistShelfTags(
            inputs = listOf(
                TagPipelineInput(
                    trackingId = "tag_1",
                    rawText = "ARROZ TIO JOAO 5KG R$ 28,90",
                    parsed = ParsedLabelDto(
                        productName = "Arroz Tio João 5kg",
                        brand = "Tio João",
                        netQuantity = 5.0,
                        unit = "kg",
                        regularPrice = 28.90
                    ),
                    bounds = NormalizedBounds(0.1f, 0.2f, 0.7f, 0.4f)
                )
            ),
            persistVerified = true
        )

        assertEquals(1, evaluated.size)
        val stores = database.storeDao().getAllStoresList()
        assertEquals(1, stores.size)
        assertEquals("Carrefour Express Paulista", stores.first().name)
        assertEquals("ChIJ_CARREFOUR_SP_01", stores.first().googlePlaceId)
        assertTrue(stores.first().isAutoMatched)

        // Second scan at the same Google Place reuses the existing store instead of duplicating it
        val resolvedSecond = repository.resolveAndSyncCurrentStore(forceRefresh = true)
        assertFalse(resolvedSecond.wasAutoInserted)
        assertEquals(1, database.storeDao().getAllStoresList().size)

        val records = database.priceRecordDao().observeAllRecordsWithDetails().first()
        assertEquals(1, records.size)
        assertEquals("Carrefour Express Paulista", records.first().storeName)
        assertEquals("Av. Paulista, 1471 - São Paulo", records.first().storeAddress)
        assertTrue(records.first().storeIsAutoMatched)
        assertEquals("Arroz Tio João 5kg", records.first().productName)
        assertEquals(28.90, records.first().price, 0.01)
    }
}
