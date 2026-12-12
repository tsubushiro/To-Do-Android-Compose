package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.repository.TaskRepository
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import javax.inject.Inject

class DeleteTaskUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
        private val reminderScheduler: ReminderScheduler,
    ) {
        suspend operator fun invoke(taskId: Long) {
            reminderScheduler.cancel(taskId)
            repository.deleteTask(taskId)
        }
    }
