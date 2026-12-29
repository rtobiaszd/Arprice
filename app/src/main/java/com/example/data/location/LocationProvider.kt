package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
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
    val hasGpsFix: Boolean
)

class LocationProvider(private val context: Context) {
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    suspend fun getApproximateLocation(): GeoSnapshot {
        if (!hasLocationPermission()) {
            return offlineFallback()
        }

        val lastLoc = withTimeoutOrNull(1200L) {
            suspendCancellableCoroutine { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { location ->
                        if (cont.isActive) cont.resume(location)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }

        val resolved = lastLoc ?: withTimeoutOrNull(2000L) {
            suspendCancellableCoroutine { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                fusedClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cts.token
                ).addOnSuccessListener { location ->
                    if (cont.isActive) cont.resume(location)
                }.addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

        return if (resolved != null) {
            GeoSnapshot(
                latitude = resolved.latitude,
                longitude = resolved.longitude,
                geohash = GeohashEncoder.encode(resolved.latitude, resolved.longitude, precision = 7),
                hasGpsFix = true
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
            hasGpsFix = false
        )
}
