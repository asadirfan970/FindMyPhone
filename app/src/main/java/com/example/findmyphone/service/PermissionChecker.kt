package com.example.findmyphone.service

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class SecurityStatus(
    val locationGranted: Boolean,
    val backgroundLocationGranted: Boolean,
    val smsGranted: Boolean,
    val postNotificationsGranted: Boolean,
    val notificationListenerEnabled: Boolean,
    val dndAccessGranted: Boolean,
    val overlayGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val accessibilityEnabled: Boolean,
    val deviceAdminEnabled: Boolean
) {
    val coreChecklist: List<Boolean>
        get() = listOf(
            locationGranted,
            backgroundLocationGranted,
            smsGranted,
            postNotificationsGranted,
            notificationListenerEnabled,
            dndAccessGranted,
            accessibilityEnabled
        )

    val scorePercent: Int
        get() {
            val all = coreChecklist + listOf(overlayGranted, batteryOptimizationIgnored, deviceAdminEnabled)
            return ((all.count { it }.toFloat() / all.size) * 100).toInt()
        }

    val activeShieldCount: Int
        get() = coreChecklist.count { it } + if (deviceAdminEnabled) 1 else 0

    val totalShieldCount: Int
        get() = coreChecklist.size + 1

    companion object {
        val EMPTY = SecurityStatus(
            locationGranted = false,
            backgroundLocationGranted = false,
            smsGranted = false,
            postNotificationsGranted = false,
            notificationListenerEnabled = false,
            dndAccessGranted = false,
            overlayGranted = false,
            batteryOptimizationIgnored = false,
            accessibilityEnabled = false,
            deviceAdminEnabled = false
        )
    }
}

@Singleton
class PermissionChecker @Inject constructor(
    @field:ApplicationContext private val context: Context
) {
    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBackgroundLocationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            hasLocationPermission()
        }
    }

    fun hasSmsPermission(): Boolean {
        val send = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val receive = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        return send && receive
    }

    fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasNotificationListenerAccess(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val expectedComponent = ComponentName(context, NotificationListener::class.java).flattenToString()
        return enabledListeners.contains(expectedComponent) || enabledListeners.contains(context.packageName)
    }

    fun hasDndPermission(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    fun hasOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        ) == 1
        if (!enabled) return false

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expected = ComponentName(context, AntiTheftAccessibilityService::class.java).flattenToString()
        val shortExpected = "${context.packageName}/${AntiTheftAccessibilityService::class.java.name}"
        return enabledServices.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) ||
                entry.equals(shortExpected, ignoreCase = true) ||
                entry.contains(AntiTheftAccessibilityService::class.java.simpleName)
        }
    }

    fun isDeviceAdminActive(): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(context, AntiTheftAdminReceiver::class.java))
    }

    fun getSecurityStatus(): SecurityStatus {
        return SecurityStatus(
            locationGranted = hasLocationPermission(),
            backgroundLocationGranted = hasBackgroundLocationPermission(),
            smsGranted = hasSmsPermission(),
            postNotificationsGranted = hasPostNotificationsPermission(),
            notificationListenerEnabled = hasNotificationListenerAccess(),
            dndAccessGranted = hasDndPermission(),
            overlayGranted = hasOverlayPermission(),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(),
            accessibilityEnabled = isAccessibilityServiceEnabled(),
            deviceAdminEnabled = isDeviceAdminActive()
        )
    }
}
