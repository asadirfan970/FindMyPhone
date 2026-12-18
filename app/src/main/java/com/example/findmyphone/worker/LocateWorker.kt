package com.example.findmyphone.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.findmyphone.R
import com.example.findmyphone.service.TriggerEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class LocateWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted private val workerParams: WorkerParameters,
    private val triggerEngine: TriggerEngine
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        runCatching {
            setForeground(createForegroundInfo())
        }.onFailure { e ->
            Log.w(TAG, "Could not promote LocateWorker to foreground: ${e.message}")
        }

        return try {
            val outcome = triggerEngine.executeLocateRecovery(
                source = "LocateWorker",
                keyword = "LOCATE"
            )
            if (outcome.success) {
                Result.success(
                    workDataOf(
                        "status" to outcome.summary,
                        "location" to (outcome.mapLink ?: "")
                    )
                )
            } else {
                Result.failure(workDataOf("status" to outcome.summary))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Critical error in LocateWorker", e)
            Result.failure(workDataOf("status" to (e.message ?: "Unknown error")))
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo()
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val channelId = "LocateWorkerChannel"
        val notificationManager =
            appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channel = NotificationChannel(
            channelId,
            "Location Tracking",
            NotificationManager.IMPORTANCE_LOW
        )
        notificationManager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(appContext, channelId)
            .setContentTitle("Finding Device Location")
            .setContentText("Acquiring GPS coordinates...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            ForegroundInfo(1001, notification)
        }
    }

    companion object {
        private const val TAG = "LocateWorker"
    }
}
