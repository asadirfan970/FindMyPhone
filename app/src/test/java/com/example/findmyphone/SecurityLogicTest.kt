package com.example.findmyphone

import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.service.SecurityStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SecurityLogicTest {

    @Test
    fun normalizePhone_preservesLeadingPlusAndStripsFormatting() {
        assertEquals("+923001234567", SettingsRepository.normalizePhone("+92 300-123 4567"))
        assertEquals("03001234567", SettingsRepository.normalizePhone("0300-1234567"))
    }

    @Test
    fun normalizePhone_rejectsShortOrBlankInputs() {
        assertEquals("", SettingsRepository.normalizePhone(""))
        assertEquals("", SettingsRepository.normalizePhone("   "))
        assertEquals("", SettingsRepository.normalizePhone("12345"))
    }

    @Test
    fun securityStatus_computesScoreAndCountsAccurately() {
        val full = SecurityStatus(
            locationGranted = true,
            backgroundLocationGranted = true,
            smsGranted = true,
            postNotificationsGranted = true,
            notificationListenerEnabled = true,
            dndAccessGranted = true,
            overlayGranted = true,
            batteryOptimizationIgnored = true,
            accessibilityEnabled = true,
            deviceAdminEnabled = true
        )
        assertEquals(100, full.scorePercent)
        assertEquals(8, full.activeShieldCount)
        assertEquals(8, full.totalShieldCount)

        val half = full.copy(
            backgroundLocationGranted = false,
            dndAccessGranted = false,
            overlayGranted = false,
            batteryOptimizationIgnored = false,
            deviceAdminEnabled = false
        )
        assertEquals(50, half.scorePercent)
        assertEquals(5, half.activeShieldCount)
    }
}
