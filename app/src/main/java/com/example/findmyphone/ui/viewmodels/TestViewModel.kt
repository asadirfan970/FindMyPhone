package com.example.findmyphone.ui.viewmodels

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.findmyphone.data.AppSettings
import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.service.AlarmManager
import com.example.findmyphone.service.DndManager
import com.example.findmyphone.service.LocationHelper
import com.example.findmyphone.service.NotificationListener
import com.example.findmyphone.service.PermissionChecker
import com.example.findmyphone.service.SecurityStatus
import com.example.findmyphone.service.SmsHelper
import com.example.findmyphone.service.TriggerEngine
import com.example.findmyphone.worker.LocateWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class TestViewModel @Inject constructor(
    @field:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val locationHelper: LocationHelper,
    private val smsHelper: SmsHelper,
    private val workManager: WorkManager,
    private val alarmManager: AlarmManager,
    private val dndManager: DndManager,
    private val permissionChecker: PermissionChecker,
    private val triggerEngine: TriggerEngine
) : ViewModel() {

    val contacts = settingsRepository.contacts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val isAlarmActive: StateFlow<Boolean> = alarmManager.isAlarmActive
    val isListenerBound: StateFlow<Boolean> = NotificationListener.isConnected

    private val _securityStatus = MutableStateFlow(SecurityStatus.EMPTY)
    val securityStatus: StateFlow<SecurityStatus> = _securityStatus.asStateFlow()

    private val _testResult = MutableStateFlow("")
    val testResult: StateFlow<String> = _testResult.asStateFlow()

    init {
        refreshStatus()
    }

    fun refreshStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _securityStatus.value = permissionChecker.getSecurityStatus()
            NotificationListener.ensureBound(context)
        }
    }

    fun simulateAnyAppKeywordTrigger() {
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            triggerEngine.processIncomingMessage(
                source = "Simulated (WhatsApp/IG)",
                content = "Test message ${settings.locateKeyword}"
            )
            _testResult.value = "Simulated incoming '${settings.locateKeyword}' notification — check Logs in a few seconds."
        }
    }

    fun testAlarmToggle() {
        viewModelScope.launch {
            if (alarmManager.isAlarmActive.value) {
                alarmManager.stopAlarm()
                dndManager.restoreAudioPolicy()
                _testResult.value = "Alarm stopped and audio restored."
            } else {
                val settings: AppSettings = settingsRepository.settings.first()
                val hasDnd = dndManager.hasDndPermission()
                dndManager.applyAlarmAudioPolicy(
                    overrideDnd = settings.overrideDndEnabled,
                    maxVolume = settings.maxVolumeEnabled
                )
                alarmManager.startAlarm(vibrate = settings.vibrateOnAlarm)
                _testResult.value = if (settings.overrideDndEnabled && !hasDnd) {
                    "Alarm ringing — Grant 'Do Not Disturb Override' in Permissions so DND turns off."
                } else {
                    "Test alarm ringing & DND turned off (tap again to stop)."
                }
            }
        }
    }

    fun testLocation() {
        viewModelScope.launch {
            try {
                _testResult.value = "Fetching GPS/network location..."
                val result = locationHelper.getBestAvailableLocation()
                val loc = result.location
                _testResult.value = if (loc != null) {
                    val freshTag = if (result.isFresh) "Live" else "LastKnown"
                    "$freshTag location: ${loc.latitude}, ${loc.longitude} (±${loc.accuracy.toInt()}m)"
                } else {
                    "Location unavailable: ${result.failureReason ?: "Check permissions & GPS"}"
                }
            } catch (e: Exception) {
                _testResult.value = "Location error: ${e.message}"
                Log.e("TestViewModel", "Error getting location", e)
            }
        }
    }

    fun testSms(phoneNumber: String) {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                _testResult.value = "Sending test SMS to $phoneNumber..."
            }
            val result = smsHelper.sendSms(phoneNumber, "Test SMS from Find My Phone Anti-Theft")
            withContext(Dispatchers.Main) {
                _testResult.value = if (result.isSuccess) {
                    "Confirmed: ${result.getOrNull()} to $phoneNumber."
                } else {
                    "SMS failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
                }
            }
        }
    }

    fun triggerLocateWorker() {
        viewModelScope.launch {
            if (contacts.value.isEmpty()) {
                _testResult.value = "Add at least one emergency contact in Settings first."
                return@launch
            }
            _testResult.value = "Running location + SMS recovery..."
            val workRequest = OneTimeWorkRequestBuilder<LocateWorker>().build()
            workManager.enqueueUniqueWork(
                "locate_device_test",
                ExistingWorkPolicy.REPLACE,
                workRequest
            )

            workManager.getWorkInfoByIdFlow(workRequest.id).collect { info ->
                if (info == null) return@collect
                when (info.state) {
                    WorkInfo.State.ENQUEUED -> _testResult.value = "LocateWorker queued..."
                    WorkInfo.State.RUNNING -> _testResult.value = "Acquiring GPS & verifying SMS delivery..."
                    WorkInfo.State.SUCCEEDED -> {
                        val status = info.outputData.getString("status") ?: "Location SMS sent."
                        _testResult.value = "Success: $status"
                    }
                    WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                        val status = info.outputData.getString("status") ?: "Worker failed."
                        _testResult.value = "Failed: $status"
                    }
                    else -> Unit
                }
            }
        }
    }
}
