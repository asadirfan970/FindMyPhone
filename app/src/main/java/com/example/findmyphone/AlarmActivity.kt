package com.example.findmyphone

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.service.AlarmManager
import com.example.findmyphone.service.DndManager
import com.example.findmyphone.ui.enablePeakRefreshRate
import com.example.findmyphone.ui.screens.AlarmScreen
import com.example.findmyphone.ui.theme.FindMyPhoneTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {

    @Inject
    lateinit var alarmManager: AlarmManager

    @Inject
    lateinit var dndManager: DndManager

    @Inject
    lateinit var settingsRepository: SettingsRepository

    companion object {
        const val ACTION_STOP_ALARM = "com.example.findmyphone.STOP_ALARM"
    }

    private var triggerReason by mutableStateOf("Emergency trigger detected")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enablePeakRefreshRate()
        triggerReason = intent.getStringExtra("TRIGGER_REASON") ?: "Emergency keyword detected"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Prevent dismissing the active alarm screen via system Back gesture/button
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                Log.d("AlarmActivity", "Back press blocked while alarm is active")
            }
        })

        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = AppSettings())
            FindMyPhoneTheme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AlarmScreen(
                        triggerReason = triggerReason,
                        requirePin = settings.requirePinToStopAlarm && settings.hasSecurityPin,
                        onVerifyPin = { pin -> settingsRepository.verifySecurityPin(pin) },
                        onStop = {
                            Log.d("AlarmActivity", "Alarm stopped by user")
                            stopAlarmAndFinish()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("TRIGGER_REASON")?.let {
            triggerReason = it
        }
    }

    private fun stopAlarmAndFinish() {
        runCatching {
            alarmManager.stopAlarm()
            dndManager.restoreAudioPolicy()
        }.onFailure { e ->
            Log.e("AlarmActivity", "Error stopping alarm", e)
        }

        val stopIntent = Intent(ACTION_STOP_ALARM).apply {
            setPackage(packageName)
        }
        sendBroadcast(stopIntent)
        finish()
    }
}
