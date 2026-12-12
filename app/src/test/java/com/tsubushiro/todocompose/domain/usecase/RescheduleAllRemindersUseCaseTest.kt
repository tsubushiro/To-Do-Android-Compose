package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RescheduleAllRemindersUseCaseTest {
    @Test
    fun invoke_schedulesOnlyIncompleteTasksWithFutureReminders() =
        runTest {
            val repository = FakeTaskRepository()
            val scheduler = FakeReminderScheduler()
            val timeProvider = FakeTimeProvider(currentMillis = 10_000L)

            // 対象外1：完了済み
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "完了済",
                    isCompleted = true,
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 1L,
                    updatedAtEpochMillis = 1L,
                ),
            )
            // 対象外2：リマインダーなし
            repository.insertTask(
                Task(
                    id = 2L,
                    title = "通知なし",
                    isCompleted = false,
                    reminderAtEpochMillis = null,
                    createdAtEpochMillis = 1L,
                    updatedAtEpochMillis = 1L,
                ),
            )
            // 対象外3：過去時刻
            repository.insertTask(
                Task(
                    id = 3L,
                    title = "過去",
                    isCompleted = false,
                    reminderAtEpochMillis = 9_000L,
                    createdAtEpochMillis = 1L,
                    updatedAtEpochMillis = 1L,
                ),
            )
            // 対象：未完了 かつ 未来時刻
            repository.insertTask(
                Task(
                    id = 4L,
                    title = "有効1",
                    isCompleted = false,
                    reminderAtEpochMillis = 15_000L,
                    createdAtEpochMillis = 1L,
                    updatedAtEpochMillis = 1L,
                ),
            )
            repository.insertTask(
                Task(
                    id = 5L,
                    title = "有効2",
                    isCompleted = false,
                    reminderAtEpochMillis = 25_000L,
                    createdAtEpochMillis = 1L,
                    updatedAtEpochMillis = 1L,
                ),
            )

            val useCase = RescheduleAllRemindersUseCase(repository, scheduler, timeProvider)
            val count = useCase()

            assertEquals(2, count)
            assertEquals(listOf(4L, 5L), scheduler.scheduledTasks.map { it.id })
        }
}
