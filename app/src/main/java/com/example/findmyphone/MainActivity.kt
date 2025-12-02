package com.example.findmyphone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.findmyphone.ui.theme.FindMyPhoneTheme
import com.example.findmyphone.service.AlarmManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var alarmManager: AlarmManager

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install splash screen before super.onCreate()
        installSplashScreen()
        
        super.onCreate(savedInstanceState)
        
        val triggerType = intent.getStringExtra("TRIGGER_TYPE")
        
        setContent {
            FindMyPhoneTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (triggerType == "ALARM") {
                        com.example.findmyphone.ui.screens.AlarmScreen(onStop = {
                            alarmManager.stopAlarm()
                            finish()
                        })
                    } else {
                        MainNavigation()
                    }
                }
            }
        }
    }
}

@Composable
fun MainNavigation() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "splash") {
        composable("splash") { 
            com.example.findmyphone.ui.screens.SplashScreen(
                onTimeout = {
                    navController.navigate("dashboard") {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            )
        }
        composable("dashboard") { com.example.findmyphone.ui.screens.DashboardScreen(navController) }
        composable("settings") { com.example.findmyphone.ui.screens.SettingsScreen(navController) }
        composable("logs") { com.example.findmyphone.ui.screens.LogsScreen(navController) }
        composable("permissions") { com.example.findmyphone.ui.screens.PermissionsScreen(navController) }
        composable("test") { com.example.findmyphone.ui.screens.TestScreen(navController) }
    }
}


