package com.example.findmyphone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.findmyphone.service.AlarmManager
import com.example.findmyphone.ui.screens.AlarmScreen
import com.example.findmyphone.ui.theme.FindMyPhoneTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {

    @Inject
    lateinit var alarmManager: AlarmManager
    
    companion object {
        const val ACTION_STOP_ALARM = "com.example.findmyphone.STOP_ALARM"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Show on lock screen and turn screen on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        
        // For Android 10+, set window type to show over other apps
        window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        
        setContent {
            FindMyPhoneTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AlarmScreen(onStop = {
                        Log.d("AlarmActivity", "Stop button clicked")
                        stopAlarmAndFinish()
                    })
                }
            }
        }
    }
    
    private fun stopAlarmAndFinish() {
        Log.d("AlarmActivity", "Stopping alarm via AlarmManager")
        try {
            alarmManager.stopAlarm()
        } catch (e: Exception) {
            Log.e("AlarmActivity", "Error stopping alarm", e)
        }
        
        // Also send broadcast to ensure NotificationListener stops it
        Log.d("AlarmActivity", "Sending stop alarm broadcast")
        sendBroadcast(Intent(ACTION_STOP_ALARM))
        
        Log.d("AlarmActivity", "Finishing activity")
        finish()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        Log.d("AlarmActivity", "Activity destroyed")
    }
}
