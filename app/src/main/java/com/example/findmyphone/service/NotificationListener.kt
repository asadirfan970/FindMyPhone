package com.example.findmyphone.service

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.findmyphone.data.LogEntity
import com.example.findmyphone.data.Repository
import com.example.findmyphone.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NotificationListener : NotificationListenerService() {

    @Inject
    lateinit var repository: Repository

    @Inject
    lateinit var alarmManager: AlarmManager

    @Inject
    lateinit var dndManager: DndManager
    
    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val serviceScope = CoroutineScope(Dispatchers.IO)
    
    private val stopAlarmReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == com.example.findmyphone.AlarmActivity.ACTION_STOP_ALARM) {
                Log.d("NotificationListener", "Received stop alarm broadcast")
                alarmManager.stopAlarm()
            }
        }
    }
    
    override fun onCreate() {
        super.onCreate()
        Log.d("NotificationListener", "Service created, registering stop alarm receiver")
        val filter = IntentFilter(com.example.findmyphone.AlarmActivity.ACTION_STOP_ALARM)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stopAlarmReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(stopAlarmReceiver, filter)
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        Log.d("NotificationListener", "Service destroyed, unregistering receiver")
        try {
            unregisterReceiver(stopAlarmReceiver)
        } catch (e: Exception) {
            Log.e("NotificationListener", "Error unregistering receiver", e)
        }
        Log.w("NotificationListener", "❌ NotificationListener DESTROYED")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        super.onNotificationPosted(sbn)

        val packageName = sbn.packageName
        val extras = sbn.notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val text = extras.getString(Notification.EXTRA_TEXT) ?: ""

        Log.d("NotificationListener", "Notification from $packageName: $title - $text")

        // Get keywords from SettingsRepository
        serviceScope.launch {
            val triggerKeyword = settingsRepository.alarmKeyword.first()
            val locateKeyword = settingsRepository.locateKeyword.first()
            
            Log.d("NotificationListener", "Checking keywords: alarm='$triggerKeyword', locate='$locateKeyword'")

            if (title.contains(triggerKeyword, ignoreCase = true) || text.contains(triggerKeyword, ignoreCase = true)) {
                Log.d("NotificationListener", "Trigger keyword '$triggerKeyword' detected!")
                triggerAlarm(packageName, "$title: $text", triggerKeyword)
            } else if (title.contains(locateKeyword, ignoreCase = true) || text.contains(locateKeyword, ignoreCase = true)) {
                Log.d("NotificationListener", "Locate keyword '$locateKeyword' detected!")
                triggerLocate(packageName, "$title: $text", locateKeyword)
            }
        }
    }

    private fun triggerAlarm(packageName: String, message: String, keyword: String) {
        Log.d("NotificationListener", "Triggering alarm...")
        
        // Set max volume and disable DND
        dndManager.setMaxVolume()
        
        // Start alarm sound
        alarmManager.startAlarm()
        
        // Launch full-screen alarm activity
        val intent = Intent(this, com.example.findmyphone.AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
        
        // Log the event
        CoroutineScope(Dispatchers.IO).launch {
            repository.addLog(
                LogEntity(
                    timestamp = System.currentTimeMillis(),
                    triggerType = "ALARM",
                    keyword = keyword,
                    sourceApp = packageName,
                    messageContent = message,
                    actionTaken = "Alarm triggered",
                    locationData = null
                )
            )
        }
    }

    private fun triggerLocate(packageName: String, message: String, keyword: String) {
        Log.d("NotificationListener", "Triggering locate...")
        
        // Log the event
        CoroutineScope(Dispatchers.IO).launch {
            repository.addLog(
                LogEntity(
                    timestamp = System.currentTimeMillis(),
                    triggerType = "LOCATE",
                    keyword = keyword,
                    sourceApp = packageName,
                    messageContent = message,
                    actionTaken = "Location request triggered",
                    locationData = null
                )
            )
        }
        
        // Enqueue LocateWorker
        Log.d("NotificationListener", "Enqueuing LocateWorker (Expedited)...")
        val workRequest = androidx.work.OneTimeWorkRequestBuilder<com.example.findmyphone.worker.LocateWorker>()
            .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
            
        androidx.work.WorkManager.getInstance(this).enqueue(workRequest)
        Log.d("NotificationListener", "LocateWorker enqueued successfully")
    }
    
    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i("NotificationListener", "✅ NotificationListener CONNECTED - Service is active and listening")
    }
    
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w("NotificationListener", "⚠️ NotificationListener DISCONNECTED - Service stopped!")
        // The system will automatically try to reconnect
    }
}
