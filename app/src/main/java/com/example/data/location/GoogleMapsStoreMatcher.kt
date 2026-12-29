package com.example.data.location

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }
}

data class MatchedGooglePlace(
    val placeId: String,
    val name: String,
    val address: String?,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double
)

sealed interface GooglePlacesMatchOutcome {
    data class Matched(val place: MatchedGooglePlace) : GooglePlacesMatchOutcome
    data object NoNearbyCommerce : GooglePlacesMatchOutcome
    data object MissingApiKey : GooglePlacesMatchOutcome
    data class NetworkOrApiError(val message: String) : GooglePlacesMatchOutcome
}

@Serializable
private data class NearbySearchRequest(
    val includedTypes: List<String>? = null,
    val excludedTypes: List<String>? = null,
    val maxResultCount: Int = 6,
    val rankPreference: String = "DISTANCE",
    val languageCode: String = "pt-BR",
    val locationRestriction: LocationRestrictionDto
)

@Serializable
private data class LocationRestrictionDto(
    val circle: CircleDto
)

@Serializable
private data class CircleDto(
    val center: LatLngDto,
    val radius: Double
)

@Serializable
private data class LatLngDto(
    val latitude: Double,
    val longitude: Double
)

@Serializable
private data class NearbySearchResponse(
    val places: List<GooglePlaceDto> = emptyList()
)

@Serializable
private data class GooglePlaceDto(
    val id: String? = null,
    val displayName: DisplayNameDto? = null,
    val formattedAddress: String? = null,
    val location: LatLngDto? = null,
    val primaryType: String? = null,
    val types: List<String> = emptyList()
)

@Serializable
private data class DisplayNameDto(
    val text: String? = null
)

interface StorePlaceMatcher {
    suspend fun findNearestCommerce(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): GooglePlacesMatchOutcome
}

class GoogleMapsStoreMatcher(
    private val apiKeyProvider: () -> String = { BuildConfig.GOOGLE_MAPS_API_KEY },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) : StorePlaceMatcher {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val cacheMutex = Mutex()
    private var cachedLat: Double? = null
    private var cachedLon: Double? = null
    private var cachedAtMs: Long = 0L
    private var cachedOutcome: GooglePlacesMatchOutcome? = null

    override suspend fun findNearestCommerce(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean
    ): GooglePlacesMatchOutcome {
        val key = apiKeyProvider().trim()
        if (key.isEmpty() || key == PLACEHOLDER_KEY) {
            return GooglePlacesMatchOutcome.MissingApiKey
        }

        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cacheMutex.withLock {
                val cLat = cachedLat
                val cLon = cachedLon
                val prev = cachedOutcome
                if (cLat != null && cLon != null && prev != null &&
                    (now - cachedAtMs) <= CACHE_TTL_MS &&
                    GeoMath.haversineMeters(cLat, cLon, latitude, longitude) <= CACHE_RADIUS_METERS
                ) {
                    return prev
                }
            }
        }

        val outcome = withContext(Dispatchers.IO) {
            // Pass 1: focused on retail / commerce categories
            val retailAttempt = executeNearbySearch(
                apiKey = key,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = 150.0,
                includedTypes = RETAIL_PLACE_TYPES,
                excludedTypes = null
            )

            val resolved = when (retailAttempt) {
                is GooglePlacesMatchOutcome.Matched -> retailAttempt
                is GooglePlacesMatchOutcome.NoNearbyCommerce -> {
                    // Pass 2: broad search around GPS excluding generic geographic blocks
                    executeNearbySearch(
                        apiKey = key,
                        latitude = latitude,
                        longitude = longitude,
                        radiusMeters = 100.0,
                        includedTypes = null,
                        excludedTypes = EXCLUDED_NON_COMMERCE_TYPES
                    )
                }
                else -> retailAttempt
            }
            resolved
        }

        if (outcome is GooglePlacesMatchOutcome.Matched || outcome is GooglePlacesMatchOutcome.NoNearbyCommerce) {
            cacheMutex.withLock {
                cachedLat = latitude
                cachedLon = longitude
                cachedAtMs = now
                cachedOutcome = outcome
            }
        }

        return outcome
    }

    private fun executeNearbySearch(
        apiKey: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        includedTypes: List<String>?,
        excludedTypes: List<String>?
    ): GooglePlacesMatchOutcome {
        val requestPayload = NearbySearchRequest(
            includedTypes = includedTypes,
            excludedTypes = excludedTypes,
            maxResultCount = 6,
            rankPreference = "DISTANCE",
            languageCode = "pt-BR",
            locationRestriction = LocationRestrictionDto(
                circle = CircleDto(
                    center = LatLngDto(latitude = latitude, longitude = longitude),
                    radius = radiusMeters
                )
            )
        )

        val requestBody = json.encodeToString(requestPayload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(PLACES_NEARBY_ENDPOINT)
            .post(requestBody)
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Goog-Api-Key", apiKey)
            .addHeader("X-Goog-FieldMask", FIELD_MASK)
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return GooglePlacesMatchOutcome.NetworkOrApiError(
                        "Google Places HTTP ${response.code}"
                    )
                }
                val matched = parseNearbyPlacesJson(rawBody, latitude, longitude)
                if (matched != null) {
                    GooglePlacesMatchOutcome.Matched(matched)
                } else {
                    GooglePlacesMatchOutcome.NoNearbyCommerce
                }
            }
        } catch (e: Exception) {
            GooglePlacesMatchOutcome.NetworkOrApiError(
                e.message ?: "Falha de conexão ao consultar Google Maps"
            )
        }
    }

    fun parseNearbyPlacesJson(
        rawJson: String,
        userLat: Double,
        userLon: Double
    ): MatchedGooglePlace? {
        val parsed = runCatching {
            json.decodeFromString(NearbySearchResponse.serializer(), rawJson)
        }.getOrNull() ?: return null

        val candidates = parsed.places.mapNotNull { dto ->
            val id = dto.id?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = dto.displayName?.text?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val loc = dto.location ?: return@mapNotNull null
            val distance = GeoMath.haversineMeters(userLat, userLon, loc.latitude, loc.longitude)
            val allTypes = (listOfNotNull(dto.primaryType) + dto.types).toSet()
            val isPriorityRetail = allTypes.any { it in PRIORITY_GROCERY_TYPES }
            val effectiveScore = distance - if (isPriorityRetail) 20.0 else 0.0

            effectiveScore to MatchedGooglePlace(
                placeId = id,
                name = name,
                address = dto.formattedAddress?.trim()?.takeIf { it.isNotEmpty() },
                category = mapPlaceCategory(dto.primaryType, dto.types),
                latitude = loc.latitude,
                longitude = loc.longitude,
                distanceMeters = distance
            )
        }

        return candidates.minByOrNull { it.first }?.second
    }

    companion object {
        private const val PLACES_NEARBY_ENDPOINT = "https://places.googleapis.com/v1/places:searchNearby"
        private const val FIELD_MASK =
            "places.id,places.displayName,places.formattedAddress,places.location,places.primaryType,places.types"
        private const val PLACEHOLDER_KEY = "MY_GOOGLE_MAPS_API_KEY"
        private const val CACHE_TTL_MS = 180_000L
        private const val CACHE_RADIUS_METERS = 75.0

        private val PRIORITY_GROCERY_TYPES = setOf(
            "supermarket",
            "grocery_store",
            "convenience_store",
            "drugstore",
            "pharmacy",
            "bakery",
            "butcher_shop"
        )

        private val RETAIL_PLACE_TYPES = listOf(
            "supermarket",
            "grocery_store",
            "convenience_store",
            "drugstore",
            "pharmacy",
            "department_store",
            "bakery",
            "butcher_shop",
            "liquor_store",
            "hardware_store",
            "pet_store",
            "shopping_mall",
            "store"
        )

        private val EXCLUDED_NON_COMMERCE_TYPES = listOf(
            "locality",
            "political",
            "route",
            "street_address",
            "neighborhood"
        )

        fun mapPlaceCategory(primaryType: String?, types: List<String>): String {
            val all = listOfNotNull(primaryType) + types
            return when {
                "supermarket" in all -> "Supermercado"
                "grocery_store" in all -> "Mercado"
                "pharmacy" in all || "drugstore" in all -> "Farmácia"
                "bakery" in all -> "Padaria"
                "convenience_store" in all -> "Conveniência"
                "butcher_shop" in all -> "Açougue"
                "liquor_store" in all -> "Adega / Bebidas"
                "pet_store" in all -> "Pet Shop"
                "department_store" in all -> "Loja"
                "shopping_mall" in all -> "Shopping"
                else -> "Comércio"
            }
        }
    }
}
