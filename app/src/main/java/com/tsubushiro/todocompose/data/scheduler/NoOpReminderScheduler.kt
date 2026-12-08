package com.tsubushiro.todocompose.data.scheduler

import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import javax.inject.Inject

class NoOpReminderScheduler @Inject constructor() : ReminderScheduler {
    override fun schedule(task: Task): ReminderScheduleResult =
        ReminderScheduleResult.NotScheduled

    override fun cancel(taskId: Long) = Unit
}

