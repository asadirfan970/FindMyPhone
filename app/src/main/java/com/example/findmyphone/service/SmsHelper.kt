package com.example.findmyphone.service

import android.content.Context
import android.telephony.SmsManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmsHelper @Inject constructor(@field:ApplicationContext private val context: Context) {

    fun sendSms(phoneNumber: String, message: String) {
        try {
            Log.d("SmsHelper", "Attempting to send SMS to: $phoneNumber")
            Log.d("SmsHelper", "Message: $message")
            
            val smsManager = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            
            // Split message if it's too long
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                Log.d("SmsHelper", "Message split into ${parts.size} parts")
                smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phoneNumber, null, message, null, null)
            }
            
            Log.d("SmsHelper", "SMS sent successfully to $phoneNumber")
        } catch (e: SecurityException) {
            Log.e("SmsHelper", "SMS permission denied!", e)
        } catch (e: Exception) {
            Log.e("SmsHelper", "Failed to send SMS", e)
        }
    }
}
