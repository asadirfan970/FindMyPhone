package com.example.findmyphone.ui

import android.app.Activity
import android.os.Build
import android.view.Display

/**
 * Requests the highest supported display refresh rate (e.g. 120Hz / 144Hz)
 * at the device's current physical resolution.
 */
fun Activity.enablePeakRefreshRate() {
    runCatching {
        val currentDisplay: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        }
        val activeMode = currentDisplay?.mode ?: return
        val bestMode = currentDisplay.supportedModes
            .filter {
                it.physicalWidth == activeMode.physicalWidth &&
                    it.physicalHeight == activeMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return

        if (bestMode.modeId != activeMode.modeId) {
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
            }
        }
    }
}
