package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class GeoSnapshot(
    val latitude: Double,
    val longitude: Double,
    val geohash: String,
    val hasGpsFix: Boolean,
    val accuracyMeters: Float? = null,
    val isPrecise: Boolean = false
)

class LocationProvider(private val context: Context) {
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || hasFineLocationPermission()
    }

    @SuppressLint("MissingPermission")
    suspend fun getApproximateLocation(): GeoSnapshot {
        if (!hasLocationPermission()) {
            return offlineFallback()
        }

        val isPrecise = hasFineLocationPermission()
        val lastLoc = withTimeoutOrNull(1200L) {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { location ->
                        if (cont.isActive) cont.resume(location)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        val now = System.currentTimeMillis()
        val isLastFresh = lastLoc != null &&
            (now - lastLoc.time) <= 120_000L &&
            (!isPrecise || !lastLoc.hasAccuracy() || lastLoc.accuracy <= 150f)

        val resolved = if (isLastFresh) {
            lastLoc
        } else {
            val priority = if (isPrecise) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }
            withTimeoutOrNull(2500L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cts = CancellationTokenSource()
                    cont.invokeOnCancellation { cts.cancel() }
                    fusedClient.getCurrentLocation(priority, cts.token)
                        .addOnSuccessListener { location ->
                            if (cont.isActive) cont.resume(location)
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }
            } ?: lastLoc
        }

        return if (resolved != null) {
            GeoSnapshot(
                latitude = resolved.latitude,
                longitude = resolved.longitude,
                geohash = GeohashEncoder.encode(resolved.latitude, resolved.longitude, precision = 7),
                hasGpsFix = true,
                accuracyMeters = if (resolved.hasAccuracy()) resolved.accuracy else null,
                isPrecise = isPrecise
            )
        } else {
            offlineFallback()
        }
    }

    private fun offlineFallback(): GeoSnapshot =
        GeoSnapshot(
            latitude = 0.0,
            longitude = 0.0,
            geohash = "local00",
            hasGpsFix = false,
            accuracyMeters = null,
            isPrecise = false
        )
}
