package com.example.findmyphone.service

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DndManager @Inject constructor(
    @field:ApplicationContext private val context: Context
) {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val lock = Any()
    private var savedVolumesCaptured = false
    private val previousVolumes = mutableMapOf<Int, Int>()

    fun hasDndPermission(): Boolean {
        return notificationManager.isNotificationPolicyAccessGranted
    }

    fun setMaxVolume() {
        applyAlarmAudioPolicy(overrideDnd = true, maxVolume = true)
    }

    fun applyAlarmAudioPolicy(overrideDnd: Boolean, maxVolume: Boolean) {
        synchronized(lock) {
            try {
                if (!savedVolumesCaptured) {
                    capturePreviousVolumes()
                }

                if (overrideDnd) {
                    forceDisableDnd()
                }

                if (maxVolume) {
                    val streamTypes = listOf(
                        AudioManager.STREAM_ALARM,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.STREAM_RING,
                        AudioManager.STREAM_NOTIFICATION
                    )

                    for (stream in streamTypes) {
                        runCatching {
                            val max = audioManager.getStreamMaxVolume(stream)
                            audioManager.setStreamVolume(stream, max, 0)
                        }.onFailure { e ->
                            Log.e(TAG, "Error setting max volume for stream $stream", e)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error applying alarm audio policy", e)
            }
        }
    }

    fun forceDisableDnd(): Boolean {
        var success = false
        try {
            if (hasDndPermission()) {
                Log.d(TAG, "Disabling DND via NotificationManager (current=${notificationManager.currentInterruptionFilter})")
                notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                success = true
            } else {
                Log.w(TAG, "Notification policy access not granted; trying NotificationListener fallback")
            }

            // Secondary path: NotificationListenerService can also request interruption filter change
            NotificationListener.requestDisableDnd()?.let {
                if (it) success = true
            }

            runCatching {
                audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
            }.onFailure { e ->
                Log.e(TAG, "Failed to set ringer mode NORMAL", e)
            }

            // Verify & retry after 250ms for OEM ROMs (Xiaomi/Samsung/Oppo) where ringerMode & DND race
            mainHandler.postDelayed({
                runCatching {
                    if (notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) {
                        if (hasDndPermission()) {
                            notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                        }
                        NotificationListener.requestDisableDnd()
                        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    }
                }
            }, 250L)
        } catch (e: Exception) {
            Log.e(TAG, "Error disabling DND", e)
        }
        return success
    }

    /**
     * Restores stream volumes after an emergency alarm stops.
     * Note: DND intentionally remains OFF so the device stays reachable after an emergency trigger.
     */
    fun restoreAudioPolicy() {
        synchronized(lock) {
            if (!savedVolumesCaptured) return
            try {
                previousVolumes.forEach { (stream, volume) ->
                    runCatching {
                        audioManager.setStreamVolume(stream, volume, 0)
                    }
                }
                Log.d(TAG, "Restored previous audio volumes (DND kept off)")
            } catch (e: Exception) {
                Log.e(TAG, "Error restoring audio volumes", e)
            } finally {
                previousVolumes.clear()
                savedVolumesCaptured = false
            }
        }
    }

    private fun capturePreviousVolumes() {
        val streamTypes = listOf(
            AudioManager.STREAM_ALARM,
            AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_NOTIFICATION
        )
        previousVolumes.clear()
        for (stream in streamTypes) {
            runCatching {
                previousVolumes[stream] = audioManager.getStreamVolume(stream)
            }
        }
        savedVolumesCaptured = true
    }

    companion object {
        private const val TAG = "DndManager"
    }
}
