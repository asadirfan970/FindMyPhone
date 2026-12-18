package com.example.findmyphone.service

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class LocationFetchResult(
    val location: Location?,
    val isFresh: Boolean,
    val locationEnabled: Boolean,
    val hasPermission: Boolean,
    val failureReason: String? = null
)

@Singleton
class LocationHelper @Inject constructor(
    @field:ApplicationContext private val context: Context
) {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private val systemLocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(): Boolean {
        return systemLocationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            systemLocationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    fun openLocationSettings() {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun getCurrentLocation(): Location? {
        return getBestAvailableLocation().location
    }

    @SuppressLint("MissingPermission")
    suspend fun getBestAvailableLocation(): LocationFetchResult {
        if (!hasLocationPermission()) {
            Log.e(TAG, "Location permission not granted")
            return LocationFetchResult(
                location = null,
                isFresh = false,
                locationEnabled = isLocationEnabled(),
                hasPermission = false,
                failureReason = "Location permission denied"
            )
        }

        val enabled = isLocationEnabled()
        val cachedBest = getFreshestLastKnownLocation()

        // If we already have a very recent (<60s) accurate cached fix, return immediately
        if (cachedBest != null &&
            System.currentTimeMillis() - cachedBest.time < 60_000L &&
            cachedBest.accuracy <= 100f
        ) {
            return LocationFetchResult(
                location = cachedBest,
                isFresh = true,
                locationEnabled = enabled,
                hasPermission = true
            )
        }

        if (!enabled) {
            return if (cachedBest != null) {
                LocationFetchResult(
                    location = cachedBest,
                    isFresh = false,
                    locationEnabled = false,
                    hasPermission = true
                )
            } else {
                LocationFetchResult(
                    location = null,
                    isFresh = false,
                    locationEnabled = false,
                    hasPermission = true,
                    failureReason = "GPS/Location turned off & no cached fix"
                )
            }
        }

        // Try live location across FusedLocation + native LocationManager within 14s
        val liveFix = withTimeoutOrNull(14_000L) {
            fetchLiveLocationParallel()
        }

        if (liveFix != null) {
            return LocationFetchResult(
                location = liveFix,
                isFresh = true,
                locationEnabled = true,
                hasPermission = true
            )
        }

        // Fallback to freshest last known fix from any provider
        val fallback = getFreshestLastKnownLocation() ?: cachedBest
        return if (fallback != null) {
            LocationFetchResult(
                location = fallback,
                isFresh = false,
                locationEnabled = true,
                hasPermission = true
            )
        } else {
            LocationFetchResult(
                location = null,
                isFresh = false,
                locationEnabled = true,
                hasPermission = true,
                failureReason = "No GPS/network fix (indoors or background restricted)"
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLiveLocationParallel(): Location? = coroutineScope {
        val fusedHigh = async { requestFusedLocation(Priority.PRIORITY_HIGH_ACCURACY) }
        val fusedBalanced = async { requestFusedLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY) }
        val nativeNetwork = async { requestNativeLocation(LocationManager.NETWORK_PROVIDER) }
        val nativeGps = async { requestNativeLocation(LocationManager.GPS_PROVIDER) }

        val high = withTimeoutOrNull(9_000L) { fusedHigh.await() }
        if (high != null) return@coroutineScope high

        val balanced = withTimeoutOrNull(4_000L) { fusedBalanced.await() }
        if (balanced != null) return@coroutineScope balanced

        val net = withTimeoutOrNull(3_000L) { nativeNetwork.await() }
        if (net != null) return@coroutineScope net

        withTimeoutOrNull(3_000L) { nativeGps.await() }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFusedLocation(priority: Int): Location? {
        return try {
            suspendCancellableCoroutine { continuation ->
                val cts = CancellationTokenSource()
                fusedLocationClient.getCurrentLocation(priority, cts.token)
                    .addOnSuccessListener { loc ->
                        if (continuation.isActive) continuation.resume(loc)
                    }
                    .addOnFailureListener {
                        if (continuation.isActive) continuation.resume(null)
                    }
                continuation.invokeOnCancellation { cts.cancel() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fused location error: ${e.message}")
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestNativeLocation(provider: String): Location? {
        return try {
            if (!systemLocationManager.isProviderEnabled(provider)) return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                suspendCancellableCoroutine { continuation ->
                    val signal = CancellationSignal()
                    val executor = Executors.newSingleThreadExecutor()
                    systemLocationManager.getCurrentLocation(
                        provider,
                        signal,
                        executor
                    ) { loc ->
                        if (continuation.isActive) continuation.resume(loc)
                        executor.shutdown()
                    }
                    continuation.invokeOnCancellation {
                        signal.cancel()
                        executor.shutdown()
                    }
                }
            } else {
                suspendCancellableCoroutine { continuation ->
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (continuation.isActive) continuation.resume(location)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(p: String) {}
                        override fun onProviderDisabled(p: String) {}
                    }
                    @Suppress("DEPRECATION")
                    systemLocationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                    continuation.invokeOnCancellation {
                        runCatching { systemLocationManager.removeUpdates(listener) }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Native location ($provider) failed: ${e.message}")
            null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getFreshestLastKnownLocation(): Location? {
        val candidates = mutableListOf<Location>()

        runCatching {
            val fusedLast = withTimeoutOrNull(2_000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    fusedLocationClient.lastLocation
                        .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
            if (fusedLast != null) candidates.add(fusedLast)
        }

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        for (provider in providers) {
            runCatching {
                systemLocationManager.getLastKnownLocation(provider)?.let { candidates.add(it) }
            }
        }

        return candidates.maxByOrNull { it.time }
    }

    companion object {
        private const val TAG = "LocationHelper"
    }
}
