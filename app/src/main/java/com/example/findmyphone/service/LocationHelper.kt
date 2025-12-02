package com.example.findmyphone.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.provider.Settings
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class LocationHelper @Inject constructor(@field:ApplicationContext private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)

    fun isLocationEnabled(): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
               locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    fun openLocationSettings() {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Location? {
        return try {
            Log.d("LocationHelper", "Starting location fetch...")
            
            if (!isLocationEnabled()) {
                Log.e("LocationHelper", "Location services disabled, trying last known location")
                return getLastKnownLocation()
            }
            
            // Try to get current location with timeout
            val currentLocation = withTimeoutOrNull(60000L) { // 60 second timeout
                getCurrentLocationWithRetry()
            }
            
            if (currentLocation != null) {
                Log.d("LocationHelper", "✅ Got current location: ${currentLocation.latitude}, ${currentLocation.longitude}")
                return currentLocation
            }
            
            // Fallback to last known location
            Log.w("LocationHelper", "Current location timeout, trying last known location")
            val lastKnown = getLastKnownLocation()
            
            if (lastKnown != null) {
                Log.d("LocationHelper", "✅ Got last known location: ${lastKnown.latitude}, ${lastKnown.longitude}")
                return lastKnown
            }
            
            Log.e("LocationHelper", "❌ No location available")
            null
        } catch (e: Exception) {
            Log.e("LocationHelper", "Error getting location", e)
            // Try last known as final fallback
            getLastKnownLocation()
        }
    }
    
    @SuppressLint("MissingPermission")
    private suspend fun getCurrentLocationWithRetry(maxRetries: Int = 3): Location? {
        repeat(maxRetries) { attempt ->
            try {
                Log.d("LocationHelper", "Location attempt ${attempt + 1}/$maxRetries")
                
                val location = suspendCancellableCoroutine { continuation ->
                    val cancellationTokenSource = CancellationTokenSource()
                    
                    // Try high accuracy first
                    fusedLocationClient.getCurrentLocation(
                        Priority.PRIORITY_HIGH_ACCURACY,
                        cancellationTokenSource.token
                    ).addOnSuccessListener { loc ->
                        if (loc != null) {
                            Log.d("LocationHelper", "High accuracy location obtained")
                            continuation.resume(loc)
                        } else {
                            Log.w("LocationHelper", "High accuracy returned null")
                            continuation.resume(null)
                        }
                    }.addOnFailureListener { exception ->
                        Log.e("LocationHelper", "High accuracy failed: ${exception.message}")
                        continuation.resume(null)
                    }

                    continuation.invokeOnCancellation {
                        cancellationTokenSource.cancel()
                    }
                }
                
                if (location != null) {
                    return location
                }
                
                // If high accuracy failed, try balanced power
                if (attempt < maxRetries - 1) {
                    Log.d("LocationHelper", "Trying balanced power mode...")
                    delay(2000) // Wait 2 seconds before retry
                    
                    val balancedLocation = suspendCancellableCoroutine<Location?> { continuation ->
                        val cancellationTokenSource = CancellationTokenSource()
                        
                        fusedLocationClient.getCurrentLocation(
                            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                            cancellationTokenSource.token
                        ).addOnSuccessListener { loc ->
                            continuation.resume(loc)
                        }.addOnFailureListener {
                            continuation.resume(null)
                        }

                        continuation.invokeOnCancellation {
                            cancellationTokenSource.cancel()
                        }
                    }
                    
                    if (balancedLocation != null) {
                        return balancedLocation
                    }
                }
                
            } catch (e: Exception) {
                Log.e("LocationHelper", "Attempt ${attempt + 1} failed", e)
                if (attempt < maxRetries - 1) {
                    delay(1000) // Wait before retry
                }
            }
        }
        
        return null
    }
    
    @SuppressLint("MissingPermission")
    private suspend fun getLastKnownLocation(): Location? {
        return try {
            suspendCancellableCoroutine { continuation ->
                fusedLocationClient.lastLocation
                    .addOnSuccessListener { location ->
                        if (location != null) {
                            val age = System.currentTimeMillis() - location.time
                            Log.d("LocationHelper", "Last known location age: ${age / 1000}s")
                        }
                        continuation.resume(location)
                    }
                    .addOnFailureListener { exception ->
                        Log.e("LocationHelper", "Failed to get last known location", exception)
                        continuation.resume(null)
                    }
            }
        } catch (e: Exception) {
            Log.e("LocationHelper", "Error in getLastKnownLocation", e)
            null
        }
    }
}
