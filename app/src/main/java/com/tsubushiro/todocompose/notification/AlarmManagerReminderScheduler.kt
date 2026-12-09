package com.tsubushiro.todocompose.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import com.tsubushiro.todocompose.notification.NotificationHelper.Companion.toRequestCode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmManagerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) : ReminderScheduler {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun schedule(task: Task): ReminderScheduleResult {
        if (task.id <= 0L) {
            return ReminderScheduleResult.NotScheduled
        }

        val triggerAtMillis = task.reminderAtEpochMillis
        if (task.isCompleted || triggerAtMillis == null) {
            cancel(task.id)
            return ReminderScheduleResult.NotScheduled
        }

        val pendingIntent = buildPendingIntent(
            taskId = task.id,
            title = task.title,
            priorityName = task.priority.name,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return ReminderScheduleResult.NotScheduled

        val canUseExactAlarm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()

        if (canUseExactAlarm) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return ReminderScheduleResult.ExactScheduled
            } catch (_: SecurityException) {
                // 権限確認直後の取り消し等によるレースコンディション時は非厳密アラームへフォールバック
            }
        }

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
        return ReminderScheduleResult.InexactFallbackScheduled
    }

    override fun cancel(taskId: Long) {
        val pendingIntent = buildPendingIntent(
            taskId = taskId,
            title = "",
            priorityName = "",
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun buildPendingIntent(
        taskId: Long,
        title: String,
        priorityName: String,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_SHOW_REMINDER
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_TASK_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_TASK_PRIORITY, priorityName)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toRequestCode(),
            intent,
            flags
        )
    }
}

