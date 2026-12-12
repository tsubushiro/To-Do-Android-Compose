package com.tsubushiro.todocompose.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tsubushiro.todocompose.domain.model.Priority
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject
    lateinit var notificationHelper: NotificationHelper

    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        handleReceive(intent)
    }

    /**
     * Unit Test から Hilt の BroadcastReceiver 注入機構を介さず直接検証できるように分離
     */
    internal fun handleReceive(intent: Intent?) {
        if (intent?.action != ACTION_SHOW_REMINDER) return

        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val title = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty()
        if (taskId <= 0L || title.isBlank()) return

        val priorityName = intent.getStringExtra(EXTRA_TASK_PRIORITY)
        val priority =
            runCatching {
                Priority.valueOf(priorityName.orEmpty())
            }.getOrDefault(Priority.NORMAL)

        notificationHelper.showTaskReminder(
            taskId = taskId,
            title = title,
            priority = priority,
        )
    }

    companion object {
        const val ACTION_SHOW_REMINDER = "com.tsubushiro.todocompose.action.SHOW_REMINDER"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_TASK_PRIORITY = "extra_task_priority"
    }
}
