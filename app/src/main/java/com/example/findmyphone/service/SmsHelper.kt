package com.example.findmyphone.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class SmsHelper @Inject constructor(
    @field:ApplicationContext private val context: Context
) {
    private val requestCounter = AtomicInteger(1000)

    suspend fun sendSms(phoneNumber: String, message: String): Result<String> {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return Result.failure(SecurityException("SEND_SMS permission not granted"))
        }

        val cleanNumber = phoneNumber.trim()
        if (cleanNumber.isEmpty()) {
            return Result.failure(IllegalArgumentException("Phone number is empty"))
        }

        val candidates = getCandidateSmsManagers()
        if (candidates.isEmpty()) {
            return Result.failure(IllegalStateException("No SmsManager available on this device"))
        }

        var lastError: String? = null
        for ((label, smsManager) in candidates) {
            val attempt = sendWithVerification(smsManager, cleanNumber, message, label)
            if (attempt.isSuccess) {
                return attempt
            }
            lastError = attempt.exceptionOrNull()?.message
            Log.w(TAG, "SMS attempt via [$label] failed: $lastError")
        }

        return Result.failure(IllegalStateException(lastError ?: "SMS delivery failed on all SIMs"))
    }

    @SuppressLint("MissingPermission")
    private fun getCandidateSmsManagers(): List<Pair<String, SmsManager>> {
        val result = mutableListOf<Pair<String, SmsManager>>()
        val seenSubIds = mutableSetOf<Int>()

        fun addSubId(subId: Int, label: String) {
            if (subId == SubscriptionManager.INVALID_SUBSCRIPTION_ID || subId in seenSubIds) return
            val mgr = createSmsManagerForSubId(subId) ?: return
            seenSubIds.add(subId)
            result.add(label to mgr)
        }

        val defaultSmsSub = SubscriptionManager.getDefaultSmsSubscriptionId()
        addSubId(defaultSmsSub, "DefaultSMS($defaultSmsSub)")

        val defaultDataSub = SubscriptionManager.getDefaultDataSubscriptionId()
        addSubId(defaultDataSub, "DefaultData($defaultDataSub)")

        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPhoneState) {
            runCatching {
                val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                subManager?.activeSubscriptionInfoList?.forEach { info ->
                    addSubId(info.subscriptionId, "SIM${info.simSlotIndex + 1}(${info.subscriptionId})")
                }
            }
        }

        val fallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        if (fallback != null && result.none { it.second.subscriptionId == fallback.subscriptionId }) {
            result.add("SystemDefault" to fallback)
        }

        return result
    }

    private fun createSmsManagerForSubId(subId: Int): SmsManager? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subId)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getSmsManagerForSubscriptionId(subId)
            }
        }.getOrNull()
    }

    private suspend fun sendWithVerification(
        smsManager: SmsManager,
        phoneNumber: String,
        message: String,
        label: String
    ): Result<String> {
        val parts = smsManager.divideMessage(message)
        if (parts.isNullOrEmpty()) {
            return Result.failure(IllegalArgumentException("Empty SMS content"))
        }

        // For multipart SMS, verify at least the first part's sent callback
        val reqCode = requestCounter.incrementAndGet()
        val action = "${context.packageName}.SMS_SENT_$reqCode"

        val resultCode = withTimeoutOrNull(12_000L) {
            suspendCancellableCoroutine<Int> { continuation ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        runCatching { context.unregisterReceiver(this) }
                        if (continuation.isActive) {
                            continuation.resume(resultCode)
                        }
                    }
                }

                val filter = IntentFilter(action)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    context.registerReceiver(receiver, filter)
                }

                continuation.invokeOnCancellation {
                    runCatching { context.unregisterReceiver(receiver) }
                }

                try {
                    val sentIntent = PendingIntent.getBroadcast(
                        context,
                        reqCode,
                        Intent(action).setPackage(context.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    if (parts.size > 1) {
                        val sentIntents = ArrayList<PendingIntent?>(parts.size).apply {
                            add(sentIntent)
                            repeat(parts.size - 1) { add(null) }
                        }
                        smsManager.sendMultipartTextMessage(phoneNumber, null, parts, sentIntents, null)
                    } else {
                        smsManager.sendTextMessage(phoneNumber, null, message, sentIntent, null)
                    }
                } catch (e: Exception) {
                    runCatching { context.unregisterReceiver(receiver) }
                    if (continuation.isActive) {
                        continuation.resume(RESULT_LOCAL_EXCEPTION)
                    }
                    Log.e(TAG, "Exception dispatching SMS via $label", e)
                }
            }
        }

        return when (resultCode) {
            Activity.RESULT_OK -> {
                Log.i(TAG, "SMS confirmed sent to $phoneNumber via $label")
                Result.success("Sent via $label")
            }
            null -> {
                // Carrier callback timed out; message may still be queued by modem
                Log.w(TAG, "SMS sent callback timed out for $phoneNumber via $label")
                Result.failure(IllegalStateException("Carrier confirmation timed out ($label)"))
            }
            else -> {
                val reason = mapSmsError(resultCode)
                Result.failure(IllegalStateException("$reason ($label)"))
            }
        }
    }

    private fun mapSmsError(code: Int): String = when (code) {
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Generic SMS error (check SIM balance/default SIM)"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio is off (Airplane mode)"
        SmsManager.RESULT_ERROR_NULL_PDU -> "Invalid PDU"
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular service"
        SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "SMS rate limit exceeded"
        SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "Short code blocked"
        RESULT_LOCAL_EXCEPTION -> "SMS API exception"
        else -> "SMS error code $code"
    }

    companion object {
        private const val TAG = "SmsHelper"
        private const val RESULT_LOCAL_EXCEPTION = -999
    }
}
