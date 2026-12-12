package com.tsubushiro.todocompose.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tsubushiro.todocompose.R
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.ui.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val notificationManager: NotificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        fun createNotificationChannel() {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = CHANNEL_DESCRIPTION
                    enableLights(true)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                }
            notificationManager.createNotificationChannel(channel)
        }

        fun showTaskReminder(
            taskId: Long,
            title: String,
            priority: Priority,
        ) {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            val contentIntent =
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_TASK_ID, taskId)
                }

            val requestCode = taskId.toRequestCode()
            val pendingIntent =
                PendingIntent.getActivity(
                    context,
                    requestCode,
                    contentIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

            val lightColor =
                when (priority) {
                    Priority.HIGH -> Color.RED
                    Priority.NORMAL -> Color.BLUE
                    Priority.LOW -> Color.GREEN
                }

            val notification =
                NotificationCompat
                    .Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setContentText("Priority: ${priority.name}")
                    .setSubText("To-Do Reminder")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setLights(lightColor, 3000, 3000)
                    .setContentIntent(pendingIntent)
                    .build()

            notificationManager.notify(requestCode, notification)
        }

        fun canPostNotifications(): Boolean {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return false
            }
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        companion object {
            const val CHANNEL_ID = "todo_reminder_channel"
            private const val CHANNEL_NAME = "To-Do Reminders"
            private const val CHANNEL_DESCRIPTION = "Notifications for scheduled task reminders"
            const val EXTRA_TASK_ID = "extra_task_id"

            fun Long.toRequestCode(): Int = (this xor (this ushr 32)).toInt()
        }
    }
