package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.repository.TaskRepository
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import com.tsubushiro.todocompose.domain.time.TimeProvider
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

class UpdateTaskUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
        private val reminderScheduler: ReminderScheduler,
        private val timeProvider: TimeProvider,
    ) {
        suspend operator fun invoke(
            taskId: Long,
            title: String,
            notes: String,
            priority: Priority,
            isCompleted: Boolean,
            dueDate: LocalDate?,
            reminderAtEpochMillis: Long?,
        ): Result<ReminderScheduleResult> =
            runCatching {
                val trimmedTitle = title.trim()
                if (trimmedTitle.length < CreateTaskUseCase.MIN_TITLE_LENGTH) {
                    throw TaskValidationException.TitleTooShort
                }

                val existing =
                    repository.getTaskById(taskId)
                        ?: throw TaskValidationException.TaskNotFound

                val now = timeProvider.currentTimeMillis()
                // 未完了 かつ リマインダー時刻が変更・新規設定された場合のみ未来時刻チェック
                val isReminderChanged = existing.reminderAtEpochMillis != reminderAtEpochMillis
                val isPastReminderUpdate =
                    reminderAtEpochMillis != null && isReminderChanged && reminderAtEpochMillis <= now
                if (!isCompleted && isPastReminderUpdate) {
                    throw TaskValidationException.ReminderInPast
                }

                val updatedTask =
                    existing.copy(
                        title = trimmedTitle,
                        notes = notes.trim(),
                        priority = priority,
                        isCompleted = isCompleted,
                        dueDate = dueDate,
                        reminderAtEpochMillis = reminderAtEpochMillis,
                        updatedAtEpochMillis = now,
                    )

                repository.updateTask(updatedTask)

                // 完了済み、リマインダー解除、または過去時刻になった場合は既存アラームを確実にキャンセル
                val updatedReminderAt = updatedTask.reminderAtEpochMillis
                val shouldCancelAlarm = updatedTask.isCompleted || updatedReminderAt == null || updatedReminderAt <= now
                if (shouldCancelAlarm) {
                    reminderScheduler.cancel(taskId)
                    ReminderScheduleResult.NotScheduled
                } else {
                    reminderScheduler.schedule(updatedTask)
                }
            }.onFailure { if (it is CancellationException) throw it }
    }
