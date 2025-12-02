package com.example.findmyphone.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmManager @Inject constructor(@field:ApplicationContext private val context: Context) {

    private val instanceId = System.currentTimeMillis()

    companion object {
        private var mediaPlayer: MediaPlayer? = null
        private val LOCK = Any()
    }

    init {
        Log.d("AlarmManager", "AlarmManager instance created: $instanceId")
    }

    fun startAlarm() {
        synchronized(LOCK) {
            try {
                Log.d("AlarmManager", "[$instanceId] startAlarm called")
                
                // Stop any existing alarm first
                stopAlarmInternal()

                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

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
                
                Log.d("AlarmManager", "[$instanceId] Alarm started successfully")
            } catch (e: Exception) {
                Log.e("AlarmManager", "[$instanceId] Failed to start alarm", e)
            }
        }
    }

    fun stopAlarm() {
        synchronized(LOCK) {
            Log.d("AlarmManager", "[$instanceId] stopAlarm called")
            stopAlarmInternal()
        }
    }
    
    private fun stopAlarmInternal() {
        try {
            mediaPlayer?.let { player ->
                Log.d("AlarmManager", "Stopping MediaPlayer...")
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
                Log.d("AlarmManager", "MediaPlayer released")
            }
            mediaPlayer = null
        } catch (e: Exception) {
            Log.e("AlarmManager", "Error stopping alarm", e)
            mediaPlayer = null
        }
    }
}
