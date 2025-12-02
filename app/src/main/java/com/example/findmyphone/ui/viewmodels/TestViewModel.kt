package com.example.findmyphone.ui.viewmodels

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.findmyphone.data.SettingsRepository
import com.example.findmyphone.service.LocationHelper
import com.example.findmyphone.service.SmsHelper
import com.example.findmyphone.worker.LocateWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class TestViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val locationHelper: LocationHelper,
    private val smsHelper: SmsHelper,
    private val workManager: WorkManager
) : ViewModel() {
    
    val contacts = settingsRepository.contacts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )
    
    private val _testResult = MutableStateFlow("")
    val testResult: StateFlow<String> = _testResult.asStateFlow()
    
    fun testLocation() {
        viewModelScope.launch {
            try {
                Log.d("TestViewModel", "Testing location...")
                _testResult.value = "Fetching location..."
                
                val location = locationHelper.getCurrentLocation()
                if (location != null) {
                    val result = "✅ Location: ${location.latitude}, ${location.longitude}"
                    _testResult.value = result
                    Log.d("TestViewModel", result)
                } else {
                    val result = "❌ Location is null - check permissions"
                    _testResult.value = result
                    Log.e("TestViewModel", result)
                }
            } catch (e: Exception) {
                val result = "❌ Error: ${e.message}"
                _testResult.value = result
                Log.e("TestViewModel", "Error getting location", e)
            }
        }
    }
    
    fun testSms(phoneNumber: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Log.d("TestViewModel", "Sending test SMS to: $phoneNumber")
                withContext(Dispatchers.Main) {
                    _testResult.value = "Sending SMS to $phoneNumber..."
                }
                
                smsHelper.sendSms(phoneNumber, "Test SMS from Find My Phone")
                
                val result = "✅ SMS sent to $phoneNumber"
                withContext(Dispatchers.Main) {
                    _testResult.value = result
                }
                Log.d("TestViewModel", result)
            } catch (e: Exception) {
                val result = "❌ Error: ${e.message}"
                withContext(Dispatchers.Main) {
                    _testResult.value = result
                }
                Log.e("TestViewModel", "Error sending test SMS", e)
            }
        }
    }
    
    fun triggerLocateWorker() {
        try {
            Log.d("TestViewModel", "Triggering LocateWorker...")
            _testResult.value = "Triggering LocateWorker..."
            
            val workRequest = OneTimeWorkRequestBuilder<LocateWorker>().build()
            workManager.enqueue(workRequest)
            
            val result = "✅ LocateWorker triggered - check Logcat for details"
            _testResult.value = result
            Log.d("TestViewModel", result)
        } catch (e: Exception) {
            val result = "❌ Error: ${e.message}"
            _testResult.value = result
            Log.e("TestViewModel", "Error triggering worker", e)
        }
    }
}
