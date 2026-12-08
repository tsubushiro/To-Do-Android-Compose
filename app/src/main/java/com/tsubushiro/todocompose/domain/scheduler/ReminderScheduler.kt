package com.tsubushiro.todocompose.domain.scheduler

import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task

interface ReminderScheduler {
    fun schedule(task: Task): ReminderScheduleResult
    fun cancel(taskId: Long)
}

