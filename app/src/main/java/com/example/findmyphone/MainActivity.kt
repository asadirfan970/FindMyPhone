package com.example.findmyphone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.service.AlarmManager
import com.example.findmyphone.service.DndManager
import com.example.findmyphone.ui.MainViewModel
import com.example.findmyphone.ui.enablePeakRefreshRate
import com.example.findmyphone.ui.screens.AlarmScreen
import com.example.findmyphone.ui.screens.DashboardScreen
import com.example.findmyphone.ui.screens.LogsScreen
import com.example.findmyphone.ui.screens.PermissionsScreen
import com.example.findmyphone.ui.screens.PinGateScreen
import com.example.findmyphone.ui.screens.ProtectionScreen
import com.example.findmyphone.ui.screens.SettingsScreen
import com.example.findmyphone.ui.screens.SplashScreen
import com.example.findmyphone.ui.screens.TestScreen
import com.example.findmyphone.ui.theme.FindMyPhoneTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var alarmManager: AlarmManager

    @Inject
    lateinit var dndManager: DndManager

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enablePeakRefreshRate()

        val triggerType = intent.getStringExtra("TRIGGER_TYPE")

        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = AppSettings())

            FindMyPhoneTheme(themeMode = settings.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (triggerType == "ALARM") {
                        AlarmScreen(
                            requirePin = settings.requirePinToStopAlarm && settings.hasSecurityPin,
                            onVerifyPin = { pin -> settingsRepository.verifySecurityPin(pin) },
                            onStop = {
                                alarmManager.stopAlarm()
                                dndManager.restoreAudioPolicy()
                                finish()
                            }
                        )
                    } else {
                        MainNavigation()
                    }
                }
            }
        }
    }
}

private enum class SubScreen {
    NONE, PERMISSIONS, TEST
}

private data class BottomNavItem(
    val label: String,
    val icon: ImageVector
)

private val bottomNavItems = listOf(
    BottomNavItem("Shield", Icons.Default.Shield),
    BottomNavItem("Lock Guard", Icons.Default.Lock),
    BottomNavItem("Logs", Icons.Default.History),
    BottomNavItem("Settings", Icons.Default.Settings)
)

@Composable
fun MainNavigation(mainViewModel: MainViewModel = hiltViewModel()) {
    val settings by mainViewModel.settings.collectAsState()
    var splashCompleted by remember { mutableStateOf(false) }
    var pinUnlocked by remember { mutableStateOf(false) }
    var activeSubScreen by remember { mutableStateOf(SubScreen.NONE) }

    LaunchedEffect(settings.protectionEnabled) {
        mainViewModel.syncForegroundService(settings.protectionEnabled)
    }

    if (!splashCompleted) {
        SplashScreen(onTimeout = { splashCompleted = true })
        return
    }

    if (settings.hasSecurityPin && !pinUnlocked) {
        PinGateScreen(
            onVerifyPin = { pin -> mainViewModel.verifyPin(pin) },
            onUnlocked = { pinUnlocked = true }
        )
        return
    }

    BackHandler(enabled = activeSubScreen != SubScreen.NONE) {
        activeSubScreen = SubScreen.NONE
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HomePagerShell(
            mainViewModel = mainViewModel,
            onOpenPermissions = { activeSubScreen = SubScreen.PERMISSIONS },
            onOpenTest = { activeSubScreen = SubScreen.TEST }
        )

        AnimatedVisibility(
            visible = activeSubScreen == SubScreen.PERMISSIONS,
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(240, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(160))
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PermissionsScreen(onBack = { activeSubScreen = SubScreen.NONE })
            }
        }

        AnimatedVisibility(
            visible = activeSubScreen == SubScreen.TEST,
            enter = slideInHorizontally(
                initialOffsetX = { it },
                animationSpec = tween(240, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { it },
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(160))
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                TestScreen(onBack = { activeSubScreen = SubScreen.NONE })
            }
        }
    }
}

@Composable
private fun HomePagerShell(
    mainViewModel: MainViewModel,
    onOpenPermissions: () -> Unit,
    onOpenTest: () -> Unit
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { bottomNavItems.size })
    val scope = rememberCoroutineScope()

    val switchToTab: (Int) -> Unit = remember(pagerState, scope) {
        { targetTab ->
            if (pagerState.currentPage != targetTab) {
                scope.launch {
                    pagerState.animateScrollToPage(
                        page = targetTab,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = pagerState.currentPage == index,
                        onClick = { switchToTab(index) },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(LayoutDirection.Ltr),
                    end = innerPadding.calculateEndPadding(LayoutDirection.Ltr),
                    bottom = innerPadding.calculateBottomPadding()
                )
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 3,
                flingBehavior = PagerDefaults.flingBehavior(state = pagerState),
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> DashboardScreen(
                        viewModel = mainViewModel,
                        onOpenPermissions = onOpenPermissions,
                        onOpenTest = onOpenTest,
                        onSwitchTab = switchToTab
                    )
                    1 -> ProtectionScreen(mainViewModel)
                    2 -> LogsScreen(viewModel = mainViewModel)
                    3 -> SettingsScreen()
                }
            }
        }
    }
}
