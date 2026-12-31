package com.example.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.UUID
import java.util.concurrent.TimeUnit

class ScheduledTaskWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE)?.takeIf { it.isNotBlank() } ?: "Tasfiya Ai Reminder"
        val message = inputData.getString(KEY_MESSAGE).orEmpty()

        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (nm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Scheduled AI Tasks",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifications scheduled by the user inside Tasfiya Ai"
                }
                nm.createNotificationChannel(channel)
            }
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message.ifBlank { "Scheduled task triggered." })
                .setStyle(NotificationCompat.BigTextStyle().bigText(message.ifBlank { "Scheduled task triggered." }))
                .setAutoCancel(true)
                .build()
            nm.notify(System.currentTimeMillis().toInt(), notification)
        }
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "tasfia_scheduled_tasks"
        const val KEY_TITLE = "task_title"
        const val KEY_MESSAGE = "task_message"

        fun scheduleNotification(
            context: Context,
            title: String,
            message: String,
            delayMinutes: Long
        ): UUID {
            val req = OneTimeWorkRequestBuilder<ScheduledTaskWorker>()
                .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_TITLE to title, KEY_MESSAGE to message))
                .build()
            WorkManager.getInstance(context).enqueue(req)
            return req.id
        }

        fun cancelTask(context: Context, uuid: String) {
            runCatching {
                if (uuid.isNotBlank()) {
                    WorkManager.getInstance(context).cancelWorkById(UUID.fromString(uuid))
                }
            }
        }
    }
}
