package com.tsubushiro.todocompose.fake

import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler

class FakeReminderScheduler(
    var nextScheduleResult: ReminderScheduleResult = ReminderScheduleResult.ExactScheduled
) : ReminderScheduler {

    private val _scheduledTasks = mutableListOf<Task>()
    val scheduledTasks: List<Task> get() = _scheduledTasks

    private val _canceledTaskIds = mutableListOf<Long>()
    val canceledTaskIds: List<Long> get() = _canceledTaskIds

    override fun schedule(task: Task): ReminderScheduleResult {
        _scheduledTasks.add(task)
        return nextScheduleResult
    }

    override fun cancel(taskId: Long) {
        _canceledTaskIds.add(taskId)
    }
}

