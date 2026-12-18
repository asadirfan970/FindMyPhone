package com.example.findmyphone.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.Repository
import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.data.ThemeMode
import com.example.findmyphone.service.AlarmManager
import com.example.findmyphone.service.DndManager
import com.example.findmyphone.service.ForegroundService
import com.example.findmyphone.service.PermissionChecker
import com.example.findmyphone.service.SecurityStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @field:ApplicationContext private val context: Context,
    private val repository: Repository,
    private val settingsRepository: SettingsRepository,
    private val permissionChecker: PermissionChecker,
    private val alarmManager: AlarmManager,
    private val dndManager: DndManager
) : ViewModel() {

    val logs = repository.allLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val settings = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val isAlarmActive: StateFlow<Boolean> = alarmManager.isAlarmActive

    private val _securityStatus = MutableStateFlow(SecurityStatus.EMPTY)
    val securityStatus: StateFlow<SecurityStatus> = _securityStatus.asStateFlow()

    init {
        refreshSecurityStatus()
    }

    fun refreshSecurityStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _securityStatus.value = permissionChecker.getSecurityStatus()
        }
    }

    fun setProtectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setProtectionEnabled(enabled)
            if (enabled) {
                ForegroundService.start(context)
            } else {
                ForegroundService.stop(context)
            }
        }
    }

    fun syncForegroundService(protectionEnabled: Boolean) {
        if (protectionEnabled) {
            ForegroundService.start(context)
        } else {
            ForegroundService.stop(context)
        }
    }

    fun setBlockQuickSettingsOnLock(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBlockQuickSettingsOnLock(enabled) }
    }

    fun setBlockPowerMenuOnLock(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBlockPowerMenuOnLock(enabled) }
    }

    fun setPowerMenuBlockAlways(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setPowerMenuBlockAlways(enabled) }
    }

    fun setAlarmOnTamper(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAlarmOnTamper(enabled) }
    }

    fun setTamperAlertSms(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setTamperAlertSms(enabled) }
    }

    fun setRequirePinToStopAlarm(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRequirePinToStopAlarm(enabled) }
    }

    fun setSecurityPin(pin: String) {
        viewModelScope.launch { settingsRepository.setSecurityPin(pin) }
    }

    fun clearSecurityPin() {
        viewModelScope.launch { settingsRepository.clearSecurityPin() }
    }

    suspend fun verifyPin(pin: String): Boolean {
        return settingsRepository.verifySecurityPin(pin)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun stopActiveAlarm() {
        alarmManager.stopAlarm()
        dndManager.restoreAudioPolicy()
    }

    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }
}
