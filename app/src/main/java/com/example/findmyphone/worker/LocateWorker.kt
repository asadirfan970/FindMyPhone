package com.example.findmyphone.worker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.findmyphone.R
import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.service.LocationHelper
import com.example.findmyphone.service.SmsHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class LocateWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted private val workerParams: WorkerParameters,
    private val locationHelper: LocationHelper,
    private val smsHelper: SmsHelper,
    private val settingsRepository: SettingsRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Promote to foreground service immediately to ensure location access
        setForeground(createForegroundInfo())
        
        return try {
            Log.d("LocateWorker", "========== LOCATE WORKER STARTED (FOREGROUND) ==========")
            
            // Get all configured contacts
            val contacts = settingsRepository.contacts.first()
            Log.d("LocateWorker", "Emergency contacts: ${contacts.size} configured")
            
            if (contacts.isEmpty()) {
                Log.e("LocateWorker", "❌ No contacts configured!")
                return Result.failure()
            }
            
            // Check location services status
            val isLocationEnabled = locationHelper.isLocationEnabled()
            Log.d("LocateWorker", "Location services: ${if (isLocationEnabled) "✅ ENABLED" else "❌ DISABLED"}")
            
            if (!isLocationEnabled) {
                Log.w("LocateWorker", "⚠️ Location is disabled - attempting to get last known location")
                // Note: We cannot programmatically enable GPS on Android 10+
                // We can only prompt the user via settings, but not from background worker
            }
            
            // Get current location with high accuracy
            Log.d("LocateWorker", "📍 Fetching location (high accuracy mode)...")
            val location = locationHelper.getCurrentLocation()
            
            if (location != null) {
                val mapLink = "https://www.google.com/maps/search/?api=1&query=${location.latitude},${location.longitude}"
                val accuracy = location.accuracy
                
                Log.d("LocateWorker", "✅ Location acquired:")
                Log.d("LocateWorker", "   Latitude: ${location.latitude}")
                Log.d("LocateWorker", "   Longitude: ${location.longitude}")
                Log.d("LocateWorker", "   Accuracy: ±${accuracy}m")
                
                val message = buildString {
                    append("🔍 Find My Phone - Device Located\n\n")
                    append("📍 Location: $mapLink\n")
                    append("🎯 Accuracy: ±${accuracy.toInt()}m\n")
                    if (!isLocationEnabled) {
                        append("\n⚠️ Note: Location services were disabled. This may be last known location.")
                    }
                }
                
                Log.d("LocateWorker", "📤 Sending location SMS to ${contacts.size} contact(s)")
                
                // Send SMS to all configured contacts
                contacts.forEachIndexed { index, phoneNumber ->
                    Log.d("LocateWorker", "   [${index + 1}/${contacts.size}] Sending to: $phoneNumber")
                    try {
                        smsHelper.sendSms(phoneNumber, message)
                        Log.d("LocateWorker", "   ✅ Sent successfully")
                    } catch (e: Exception) {
                        Log.e("LocateWorker", "   ❌ Failed to send to $phoneNumber: ${e.message}")
                    }
                }
                
                Log.d("LocateWorker", "========== LOCATE WORKER COMPLETED ==========")
                Result.success()
            } else {
                Log.e("LocateWorker", "❌ Could not get location")
                
                val message = buildString {
                    append("⚠️ Find My Phone - Location Unavailable\n\n")
                    append("Could not retrieve device location.\n")
                    append("Possible reasons:\n")
                    append("• Location services disabled\n")
                    append("• No GPS signal\n")
                    append("• Permission denied\n\n")
                    append("Please enable location services and try again.")
                }
                
                Log.d("LocateWorker", "📤 Sending error notification to ${contacts.size} contact(s)")
                contacts.forEach { phoneNumber ->
                    try {
                        smsHelper.sendSms(phoneNumber, message)
                    } catch (e: Exception) {
                        Log.e("LocateWorker", "Failed to send error SMS to $phoneNumber: ${e.message}")
                    }
                }
                
                Log.d("LocateWorker", "========== LOCATE WORKER FAILED ==========")
                Result.failure()
            }
        } catch (e: Exception) {
            Log.e("LocateWorker", "💥 CRITICAL ERROR in LocateWorker", e)
            e.printStackTrace()
            Result.failure()
        }
    }
    
    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo()
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val channelId = "LocateWorkerChannel"
        val channelName = "Location Tracking"
        
        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager.createNotificationChannel(channel)
        }
        
        val notification = NotificationCompat.Builder(appContext, channelId)
            .setContentTitle("Finding Device Location")
            .setContentText("Getting GPS coordinates...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
            
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                1001, 
                notification, 
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            ForegroundInfo(1001, notification)
        }
    }
}
