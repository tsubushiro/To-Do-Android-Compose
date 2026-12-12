package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.repository.TaskRepository
import com.tsubushiro.todocompose.domain.scheduler.ReminderScheduler
import com.tsubushiro.todocompose.domain.time.TimeProvider
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

class CreateTaskUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
        private val reminderScheduler: ReminderScheduler,
        private val timeProvider: TimeProvider,
    ) {
        suspend operator fun invoke(
            title: String,
            notes: String = "",
            priority: Priority = Priority.NORMAL,
            dueDate: LocalDate? = null,
            reminderAtEpochMillis: Long? = null,
        ): Result<Pair<Long, ReminderScheduleResult>> =
            runCatching {
                val trimmedTitle = title.trim()
                if (trimmedTitle.length < MIN_TITLE_LENGTH) {
                    throw TaskValidationException.TitleTooShort
                }

                val now = timeProvider.currentTimeMillis()
                if (reminderAtEpochMillis != null && reminderAtEpochMillis <= now) {
                    throw TaskValidationException.ReminderInPast
                }

                val newTask =
                    Task(
                        title = trimmedTitle,
                        notes = notes.trim(),
                        priority = priority,
                        isCompleted = false,
                        dueDate = dueDate,
                        reminderAtEpochMillis = reminderAtEpochMillis,
                        createdAtEpochMillis = now,
                        updatedAtEpochMillis = now,
                    )

                val insertedId = repository.insertTask(newTask)
                val savedTask = newTask.copy(id = insertedId)

                val scheduleResult =
                    if (savedTask.reminderAtEpochMillis != null) {
                        reminderScheduler.schedule(savedTask)
                    } else {
                        ReminderScheduleResult.NotScheduled
                    }

                insertedId to scheduleResult
            }.onFailure { if (it is CancellationException) throw it }

        companion object {
            const val MIN_TITLE_LENGTH = 2
        }
    }
