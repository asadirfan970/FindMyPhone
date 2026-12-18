package com.example.findmyphone.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmManager @Inject constructor(
    @field:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "AlarmManager"
        private var mediaPlayer: MediaPlayer? = null
        private val LOCK = Any()
    }

    private val _isAlarmActive = MutableStateFlow(false)
    val isAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun startAlarm(vibrate: Boolean = true) {
        synchronized(LOCK) {
            try {
                Log.d(TAG, "startAlarm called (vibrate=$vibrate)")
                stopAlarmInternal()

                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: Settings.System.DEFAULT_ALARM_ALERT_URI

                if (alarmUri != null) {
                    mediaPlayer = MediaPlayer().apply {
                        setDataSource(context, alarmUri)
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        isLooping = true
                        prepare()
                        start()
                    }
                } else {
                    Log.w(TAG, "No system alarm/ringtone URI available; alarm will vibrate only")
                }

                if (vibrate) {
                    startVibration()
                }
                _isAlarmActive.value = true
                Log.d(TAG, "Alarm started successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start alarm", e)
                if (vibrate) startVibration()
                _isAlarmActive.value = mediaPlayer != null
            }
        }
    }

    fun stopAlarm() {
        synchronized(LOCK) {
            Log.d(TAG, "stopAlarm called")
            stopAlarmInternal()
        }
    }

    private fun startVibration() {
        runCatching {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = longArrayOf(0, 600, 300)
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }.onFailure { e ->
            Log.e(TAG, "Failed to start vibration", e)
        }
    }

    private fun stopVibration() {
        runCatching {
            getVibrator()?.cancel()
        }.onFailure { e ->
            Log.e(TAG, "Failed to stop vibration", e)
        }
    }

    private fun stopAlarmInternal() {
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
            mediaPlayer = null
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping MediaPlayer", e)
            mediaPlayer = null
        } finally {
            stopVibration()
            _isAlarmActive.value = false
        }
    }
}
