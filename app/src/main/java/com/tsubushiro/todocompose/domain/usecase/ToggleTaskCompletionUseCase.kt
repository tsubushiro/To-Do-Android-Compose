package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.repository.TaskRepository
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import com.tsubushiro.todocompose.domain.time.TimeProvider
import javax.inject.Inject

class ToggleTaskCompletionUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
        private val reminderScheduler: ReminderScheduler,
        private val timeProvider: TimeProvider,
    ) {
        suspend operator fun invoke(
            taskId: Long,
            isCompleted: Boolean,
        ) {
            val now = timeProvider.currentTimeMillis()
            repository.updateCompletion(taskId, isCompleted, now)

            if (isCompleted) {
                reminderScheduler.cancel(taskId)
            } else {
                // 未完了に戻した際、未来のリマインダーが残っていれば再スケジュール
                val task = repository.getTaskById(taskId) ?: return
                val reminderAt = task.reminderAtEpochMillis
                if (reminderAt != null && reminderAt > now) {
                    reminderScheduler.schedule(task)
                }
            }
        }
    }
