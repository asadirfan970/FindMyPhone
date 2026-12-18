package com.example.findmyphone.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.example.findmyphone.AlarmActivity
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.LogEntity
import com.example.findmyphone.data.Repository
import com.example.findmyphone.data.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AntiTheftAccessibilityService : AccessibilityService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface AccessibilityEntryPoint {
        fun settingsRepository(): SettingsRepository
        fun repository(): Repository
        fun alarmManager(): AlarmManager
        fun dndManager(): DndManager
        fun smsHelper(): SmsHelper
    }

    companion object {
        private const val TAG = "AntiTheftA11yService"
        private const val ACTION_COOLDOWN_MS = 350L
        private const val LOG_COOLDOWN_MS = 8000L
        private const val SMS_COOLDOWN_MS = 60000L
        private const val OVERLAY_DURATION_MS = 2200L

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val SYSTEM_UI_PACKAGES = setOf(
            "com.android.systemui",
            "android",
            "com.samsung.android.globalactions",
            "com.oplus.globalactions",
            "com.coloros.globalactions",
            "com.miui.powerkeeper",
            "com.vivo.globalactions"
        )
    }

    private lateinit var entryPoint: AccessibilityEntryPoint
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var windowManager: WindowManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentSettings = AppSettings()

    private var lastActionTime = 0L
    private var lastLogTime = 0L
    private var lastSmsTime = 0L
    private var overlayView: View? = null
    private val removeOverlayRunnable = Runnable { removeShieldOverlay() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isRunning.value = true
        entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            AccessibilityEntryPoint::class.java
        )
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        serviceScope.launch {
            entryPoint.settingsRepository().settings.collect { settings ->
                currentSettings = settings
            }
        }
        Log.i(TAG, "AntiTheftAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val settings = currentSettings
        if (!settings.protectionEnabled) return
        if (!settings.blockPowerMenuOnLock && !settings.blockQuickSettingsOnLock) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg !in SYSTEM_UI_PACKAGES && !pkg.contains("globalactions")) return

        val isLocked = isDeviceLocked()
        val className = event.className?.toString().orEmpty()
        val eventText = event.text.joinToString(" ")

        // 1. Check Power Menu first (highest security priority)
        val shouldCheckPowerMenu = settings.blockPowerMenuOnLock &&
            (settings.powerMenuBlockAlways || isLocked)

        if (shouldCheckPowerMenu && isPowerMenuShown(className, eventText)) {
            handleBlockedAction(
                type = "POWER_MENU",
                bannerMessage = "Power Menu Blocked\nDevice is protected against shutdown",
                logAction = "Power menu dismissed (${if (isLocked) "locked" else "unlocked"})",
                sourcePkg = pkg,
                settings = settings
            )
            return
        }

        // 2. Check Quick Settings / Control Panel on Lock Screen
        if (settings.blockQuickSettingsOnLock && isLocked && isQuickSettingsShown(className, eventText)) {
            handleBlockedAction(
                type = "QUICK_SETTINGS",
                bannerMessage = "Control Panel Blocked\nUnlock phone to access Quick Settings",
                logAction = "Lock screen Quick Settings collapsed",
                sourcePkg = pkg,
                settings = settings
            )
        }
    }

    private fun isDeviceLocked(): Boolean {
        return keyguardManager.isKeyguardLocked || keyguardManager.isDeviceLocked
    }

    private fun isPowerMenuShown(className: String, eventText: String): Boolean {
        val lowerClass = className.lowercase()
        val lowerEvent = eventText.lowercase()

        if (lowerClass.contains("globalactions") ||
            lowerClass.contains("powermenu") ||
            lowerClass.contains("shutdowndialog")
        ) {
            return true
        }

        if (lowerEvent.contains("power off") ||
            lowerEvent.contains("shut down") ||
            lowerEvent.contains("restart")
        ) {
            return true
        }

        val root = rootInActiveWindow ?: return false
        return inspectTree(root, maxDepth = 6) { node ->
            if (!node.isVisibleToUser) return@inspectTree false
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val text = node.text?.toString()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()

            viewId.contains("global_actions") ||
                viewId.contains("power_off") ||
                viewId.contains("restart_button") ||
                text == "power off" ||
                text == "shut down" ||
                text == "restart" ||
                text == "reboot" ||
                desc == "power off" ||
                desc == "shut down" ||
                desc == "restart"
        }
    }

    private fun isQuickSettingsShown(className: String, eventText: String): Boolean {
        val lowerClass = className.lowercase()
        val lowerEvent = eventText.lowercase()

        if (lowerClass.contains("qspanel") ||
            lowerClass.contains("quicksettings") ||
            lowerClass.contains("qsfragment") ||
            lowerClass.contains("controlcenter") ||
            lowerClass.contains("brightnesscontroller")
        ) {
            return true
        }

        if (lowerEvent.contains("quick settings") || lowerEvent.contains("control center")) {
            return true
        }

        val root = rootInActiveWindow ?: return false
        return inspectTree(root, maxDepth = 7) { node ->
            if (!node.isVisibleToUser) return@inspectTree false
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val nodeClass = node.className?.toString()?.lowercase().orEmpty()

            viewId.contains("qs_panel") ||
                viewId.contains("quick_settings") ||
                viewId.contains("qs_container") ||
                viewId.contains("brightness_slider") ||
                viewId.contains("qs_tile") ||
                viewId.contains("qs_footer") ||
                viewId.contains("control_center") ||
                nodeClass.contains("qspanel") ||
                nodeClass.contains("qstile")
        }
    }

    private fun inspectTree(
        root: AccessibilityNodeInfo,
        maxDepth: Int,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): Boolean {
        var visited = 0
        fun dfs(node: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (node == null || depth > maxDepth || visited > 70) return false
            visited++
            if (predicate(node)) return true
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (dfs(child, depth + 1)) {
                    return true
                }
            }
            return false
        }
        return dfs(root, 0)
    }

    private fun handleBlockedAction(
        type: String,
        bannerMessage: String,
        logAction: String,
        sourcePkg: String,
        settings: AppSettings
    ) {
        val now = System.currentTimeMillis()
        if (now - lastActionTime < ACTION_COOLDOWN_MS) return
        lastActionTime = now

        Log.w(TAG, "Blocking unauthorized $type access from $sourcePkg")

        if (type == "QUICK_SETTINGS" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
        performGlobalAction(GLOBAL_ACTION_BACK)

        showShieldOverlay(bannerMessage)

        if (now - lastLogTime >= LOG_COOLDOWN_MS) {
            lastLogTime = now
            serviceScope.launch {
                entryPoint.repository().addLog(
                    LogEntity(
                        timestamp = now,
                        triggerType = "TAMPER_$type",
                        keyword = type,
                        sourceApp = sourcePkg,
                        messageContent = bannerMessage.replace("\n", " — "),
                        actionTaken = logAction,
                        locationData = null
                    )
                )

                if (settings.alarmOnTamper) {
                    entryPoint.dndManager().applyAlarmAudioPolicy(
                        overrideDnd = settings.overrideDndEnabled,
                        maxVolume = settings.maxVolumeEnabled
                    )
                    entryPoint.alarmManager().startAlarm(vibrate = settings.vibrateOnAlarm)
                    val intent = Intent(this@AntiTheftAccessibilityService, AlarmActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        putExtra("TRIGGER_REASON", "Tamper attempt blocked ($type)")
                    }
                    runCatching { startActivity(intent) }
                }

                if (settings.tamperAlertSms && settings.contacts.isNotEmpty() && now - lastSmsTime >= SMS_COOLDOWN_MS) {
                    lastSmsTime = now
                    val alertText = "Find My Phone Security Alert: Someone attempted to access $type while your device was locked."
                    settings.contacts.forEach { contact ->
                        entryPoint.smsHelper().sendSms(contact, alertText)
                    }
                }
            }
        }
    }

    private fun showShieldOverlay(message: String) {
        mainHandler.post {
            try {
                removeShieldOverlay()
                val container = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(48, 36, 48, 36)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#EE161B26"))
                        cornerRadius = 36f
                        setStroke(3, Color.parseColor("#FFEF4444"))
                    }
                }
                val title = TextView(this).apply {
                    text = "DEVICE PROTECTED"
                    setTextColor(Color.parseColor("#FFF87171"))
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, 8)
                }
                val body = TextView(this).apply {
                    text = message
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    gravity = Gravity.CENTER
                }
                container.addView(title)
                container.addView(body)

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 140
                }

                windowManager.addView(container, params)
                overlayView = container
                mainHandler.removeCallbacks(removeOverlayRunnable)
                mainHandler.postDelayed(removeOverlayRunnable, OVERLAY_DURATION_MS)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to show accessibility overlay", e)
            }
        }
    }

    private fun removeShieldOverlay() {
        val current = overlayView ?: return
        runCatching { windowManager.removeViewImmediate(current) }
        overlayView = null
    }

    override fun onInterrupt() {
        Log.w(TAG, "AntiTheftAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        removeShieldOverlay()
        serviceScope.cancel()
        Log.w(TAG, "AntiTheftAccessibilityService destroyed")
    }
}
