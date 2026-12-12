package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.repository.TaskRepository
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import com.tsubushiro.todocompose.domain.time.TimeProvider
import javax.inject.Inject

class RescheduleAllRemindersUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
        private val reminderScheduler: ReminderScheduler,
        private val timeProvider: TimeProvider,
    ) {
        suspend operator fun invoke(): Int {
            val now = timeProvider.currentTimeMillis()
            val candidates =
                repository
                    .getActiveReminderTasks()
                    .filter { task ->
                        val reminderAt = task.reminderAtEpochMillis
                        !task.isCompleted && reminderAt != null && reminderAt > now
                    }

            candidates.forEach { task ->
                reminderScheduler.schedule(task)
            }
            return candidates.size
        }
    }
