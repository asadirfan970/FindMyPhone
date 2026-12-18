package com.example.findmyphone.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.findmyphone.AlarmActivity
import com.example.findmyphone.R
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.LogEntity
import com.example.findmyphone.data.Repository
import com.example.findmyphone.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TriggerEngine @Inject constructor(
    @field:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val repository: Repository,
    private val alarmManager: AlarmManager,
    private val dndManager: DndManager,
    private val locationHelper: LocationHelper,
    private val smsHelper: SmsHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val triggerMutex = Mutex()

    private var lastAlarmAt = 0L
    private var lastLocateAt = 0L

    fun processIncomingMessage(source: String, content: String) {
        if (content.isBlank()) return

        scope.launch {
            val settings = settingsRepository.settings.first()
            if (!settings.protectionEnabled) return@launch

            val alarmKeyword = settings.alarmKeyword.trim()
            val locateKeyword = settings.locateKeyword.trim()

            val alarmMatched = alarmKeyword.length >= 2 &&
                content.contains(alarmKeyword, ignoreCase = true)
            val locateMatched = locateKeyword.length >= 2 &&
                content.contains(locateKeyword, ignoreCase = true)

            if (!alarmMatched && !locateMatched) return@launch

            val now = System.currentTimeMillis()
            var runAlarm = false
            var runLocate = false

            triggerMutex.withLock {
                if (alarmMatched && now - lastAlarmAt >= COOLDOWN_MS) {
                    lastAlarmAt = now
                    runAlarm = true
                }
                if (locateMatched && now - lastLocateAt >= COOLDOWN_MS) {
                    lastLocateAt = now
                    runLocate = true
                }
            }

            if (runAlarm) {
                executeAlarmTrigger(source, content, alarmKeyword, settings)
            }
            if (runLocate) {
                executeLocateRecovery(source, content, locateKeyword)
            }
        }
    }

    private suspend fun executeAlarmTrigger(
        source: String,
        message: String,
        keyword: String,
        settings: AppSettings
    ) {
        Log.i(TAG, "Executing ALARM trigger for '$keyword' from $source")

        val hadDndAccess = dndManager.hasDndPermission()
        dndManager.applyAlarmAudioPolicy(
            overrideDnd = settings.overrideDndEnabled,
            maxVolume = settings.maxVolumeEnabled
        )
        alarmManager.startAlarm(vibrate = settings.vibrateOnAlarm)

        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("TRIGGER_REASON", "Keyword \"$keyword\" from $source")
        }

        postFullScreenAlarmNotification(alarmIntent, keyword, source)
        runCatching { context.startActivity(alarmIntent) }

        val dndStatus = when {
            !settings.overrideDndEnabled -> "DND override disabled"
            hadDndAccess -> "DND turned off"
            else -> "DND access missing"
        }

        repository.addLog(
            LogEntity(
                timestamp = System.currentTimeMillis(),
                triggerType = "ALARM",
                keyword = keyword,
                sourceApp = source,
                messageContent = message.take(300),
                actionTaken = "Alarm triggered ($dndStatus, MaxVol=${settings.maxVolumeEnabled})",
                locationData = null
            )
        )
    }

    suspend fun executeLocateRecovery(
        source: String,
        message: String = "",
        keyword: String = "LOCATE"
    ): LocateOutcome {
        Log.i(TAG, "Executing LOCATE recovery from $source")

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "${context.packageName}:LocateWakeLock"
        )
        wakeLock.acquire(50_000L)

        try {
            val contacts = settingsRepository.contacts.first()
            if (contacts.isEmpty()) {
                val msg = "No emergency contacts configured"
                repository.addLog(
                    LogEntity(
                        timestamp = System.currentTimeMillis(),
                        triggerType = "LOCATE",
                        keyword = keyword,
                        sourceApp = source,
                        messageContent = message.take(300),
                        actionTaken = "Failed: $msg",
                        locationData = null
                    )
                )
                return LocateOutcome(success = false, summary = msg)
            }

            val fetchResult = locationHelper.getBestAvailableLocation()
            val batteryPct = getBatteryPercent()

            val (smsBody, mapLink) = buildLocateSmsBody(fetchResult, batteryPct)

            var sentCount = 0
            val errors = mutableListOf<String>()

            for (phone in contacts) {
                val res = smsHelper.sendSms(phone, smsBody)
                if (res.isSuccess) {
                    sentCount++
                } else {
                    errors.add(res.exceptionOrNull()?.message ?: "Send failed")
                }
            }

            val summary = if (sentCount > 0) {
                val locTag = if (fetchResult.location != null) {
                    if (fetchResult.isFresh) "Live GPS" else "LastKnown"
                } else {
                    "No GPS alert"
                }
                "$locTag SMS sent to $sentCount/${contacts.size} contact(s)"
            } else {
                "SMS failed (${errors.firstOrNull() ?: "Unknown error"})"
            }

            repository.addLog(
                LogEntity(
                    timestamp = System.currentTimeMillis(),
                    triggerType = "LOCATE",
                    keyword = keyword,
                    sourceApp = source,
                    messageContent = message.ifBlank { fetchResult.failureReason ?: "Battery $batteryPct%" }.take(300),
                    actionTaken = summary,
                    locationData = mapLink
                )
            )

            return LocateOutcome(
                success = sentCount > 0,
                summary = summary,
                mapLink = mapLink
            )
        } finally {
            if (wakeLock.isHeld) {
                runCatching { wakeLock.release() }
            }
        }
    }

    private fun buildLocateSmsBody(
        fetch: LocationFetchResult,
        batteryPct: Int
    ): Pair<String, String?> {
        val loc = fetch.location
        if (loc != null) {
            val lat = String.format(Locale.US, "%.5f", loc.latitude)
            val lng = String.format(Locale.US, "%.5f", loc.longitude)
            val acc = loc.accuracy.toInt()
            val shortLink = "https://maps.google.com/?q=$lat,$lng"
            val tag = if (fetch.isFresh) "Acc:${acc}m" else "LastKnown,Acc:${acc}m"
            // Pure ASCII GSM-7 <= 160 chars so it always sends as a single-part SMS
            val body = "FindMyPhone: $shortLink ($tag, Bat:${batteryPct}%)"
            return body to shortLink
        } else {
            val reason = fetch.failureReason ?: "GPS off"
            val body = "FindMyPhone Alert: Location unavailable ($reason). Bat:${batteryPct}%. Phone is active."
            return body to null
        }
    }

    private fun getBatteryPercent(): Int {
        return runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }.getOrDefault(-1)
    }

    private fun postFullScreenAlarmNotification(
        alarmIntent: Intent,
        keyword: String,
        source: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            ALARM_CHANNEL_ID,
            "Emergency Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            ALARM_NOTIFICATION_ID,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(AlarmActivity.ACTION_STOP_ALARM).apply {
            setPackage(context.packageName)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Find My Phone Alarm Active")
            .setContentText("Triggered by \"$keyword\" ($source)")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .addAction(0, "Stop Alarm", stopPendingIntent)
            .build()

        nm.notify(ALARM_NOTIFICATION_ID, notification)
    }

    fun cancelAlarmNotification() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ALARM_NOTIFICATION_ID)
    }

    data class LocateOutcome(
        val success: Boolean,
        val summary: String,
        val mapLink: String? = null
    )

    companion object {
        private const val TAG = "TriggerEngine"
        private const val COOLDOWN_MS = 5000L
        private const val ALARM_CHANNEL_ID = "EmergencyAlarmChannel"
        private const val ALARM_NOTIFICATION_ID = 2002
    }
}
