package com.example.findmyphone.service

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.findmyphone.AlarmActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@AndroidEntryPoint
class NotificationListener : NotificationListenerService() {

    @Inject
    lateinit var alarmManager: AlarmManager

    @Inject
    lateinit var dndManager: DndManager

    @Inject
    lateinit var triggerEngine: TriggerEngine

    private val stopAlarmReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AlarmActivity.ACTION_STOP_ALARM) {
                Log.d(TAG, "Received stop alarm broadcast")
                alarmManager.stopAlarm()
                dndManager.restoreAudioPolicy()
                triggerEngine.cancelAlarmNotification()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        val filter = IntentFilter(AlarmActivity.ACTION_STOP_ALARM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stopAlarmReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(stopAlarmReceiver, filter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        runCatching { unregisterReceiver(stopAlarmReceiver) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        super.onNotificationPosted(sbn)

        val packageName = sbn.packageName ?: return
        if (packageName == this.packageName) return
        if ((sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extractedContent = extractNotificationText(sbn.notification)
        if (extractedContent.isBlank()) return

        triggerEngine.processIncomingMessage(source = packageName, content = extractedContent)
    }

    private fun extractNotificationText(notification: Notification): String {
        val parts = mutableListOf<String>()

        fun addUnique(value: CharSequence?) {
            val str = value?.toString()?.trim().orEmpty()
            if (str.isNotEmpty() && !parts.contains(str)) {
                parts.add(str)
            }
        }

        fun extractFromBundle(extras: Bundle?) {
            if (extras == null) return
            addUnique(extras.getCharSequence(Notification.EXTRA_TITLE))
            addUnique(extras.getCharSequence(Notification.EXTRA_TITLE_BIG))
            addUnique(extras.getCharSequence(Notification.EXTRA_TEXT))
            addUnique(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            addUnique(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            addUnique(extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
            addUnique(extras.getCharSequence(Notification.EXTRA_INFO_TEXT))

            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
                addUnique(line)
            }

            // Use untyped getParcelableArray to avoid Android 13 ClassCastException on Parcelable[] -> Bundle[]
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.forEach { item ->
                val bundle = item as? Bundle ?: return@forEach
                addUnique(bundle.getCharSequence("sender"))
                addUnique(bundle.getCharSequence("text"))
            }

            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_HISTORIC_MESSAGES)?.forEach { item ->
                val bundle = item as? Bundle ?: return@forEach
                addUnique(bundle.getCharSequence("text"))
            }
        }

        extractFromBundle(notification.extras)
        addUnique(notification.tickerText)
        notification.publicVersion?.let { pub ->
            extractFromBundle(pub.extras)
        }

        return parts.joinToString(" | ")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        _isConnected.value = true
        Log.i(TAG, "NotificationListener connected (listening to all apps)")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        Log.w(TAG, "NotificationListener disconnected — requesting rebind")
        runCatching {
            requestRebind(ComponentName(this, NotificationListener::class.java))
        }
    }

    companion object {
        private const val TAG = "NotificationListener"

        @Volatile
        private var activeInstance: NotificationListener? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun ensureBound(context: Context) {
            if (_isConnected.value) return
            runCatching {
                requestRebind(ComponentName(context, NotificationListener::class.java))
            }
        }

        fun requestDisableDnd(): Boolean? {
            val instance = activeInstance ?: return null
            return runCatching {
                instance.requestInterruptionFilter(INTERRUPTION_FILTER_ALL)
                true
            }.getOrDefault(false)
        }
    }
}
