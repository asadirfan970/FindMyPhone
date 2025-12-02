package com.example.findmyphone.service

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DndManager @Inject constructor(@field:ApplicationContext private val context: Context) {

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun hasDndPermission(): Boolean {
        return notificationManager.isNotificationPolicyAccessGranted
    }

    fun setMaxVolume() {
        try {
            if (hasDndPermission()) {
                Log.d("DndManager", "Disabling DND and setting Ringer Mode to Normal")
                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
            } else {
                Log.w("DndManager", "Cannot disable DND: Permission not granted")
            }

            val streamTypes = listOf(
                AudioManager.STREAM_ALARM,
                AudioManager.STREAM_MUSIC,
                AudioManager.STREAM_RING,
                AudioManager.STREAM_NOTIFICATION
            )

            for (stream in streamTypes) {
                try {
                    val maxVolume = audioManager.getStreamMaxVolume(stream)
                    audioManager.setStreamVolume(stream, maxVolume, 0)
                } catch (e: Exception) {
                    Log.e("DndManager", "Error setting volume for stream $stream", e)
                }
            }
            Log.d("DndManager", "Max volume set for all streams")
        } catch (e: Exception) {
            Log.e("DndManager", "Error in setMaxVolume", e)
        }
    }
}
