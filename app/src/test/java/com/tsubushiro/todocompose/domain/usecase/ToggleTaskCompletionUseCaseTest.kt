package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToggleTaskCompletionUseCaseTest {
    @Test
    fun invoke_completeThenUncomplete_cancelsAndReschedulesFutureReminder() =
        runTest {
            val repository = FakeTaskRepository()
            val scheduler = FakeReminderScheduler()
            val timeProvider = FakeTimeProvider(currentMillis = 10_000L)
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "定期確認",
                    isCompleted = false,
                    reminderAtEpochMillis = 30_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            val useCase = ToggleTaskCompletionUseCase(repository, scheduler, timeProvider)

            // 1. 完了にする -> アラームキャンセル
            useCase(taskId = 1L, isCompleted = true)
            assertTrue(repository.getTaskById(1L)!!.isCompleted)
            assertEquals(listOf(1L), scheduler.canceledTaskIds)

            // 2. 未完了に戻す（まだ未来時刻） -> 再スケジュール
            timeProvider.setCurrentTimeMillis(15_000L)
            useCase(taskId = 1L, isCompleted = false)
            assertFalse(repository.getTaskById(1L)!!.isCompleted)
            assertEquals(1, scheduler.scheduledTasks.size)
            assertEquals(1L, scheduler.scheduledTasks.first().id)
        }

    @Test
    fun invoke_uncompleteWhenReminderAlreadyPassed_doesNotReschedule() =
        runTest {
            val repository = FakeTaskRepository()
            val scheduler = FakeReminderScheduler()
            val timeProvider = FakeTimeProvider(currentMillis = 40_000L)
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "期限切れタスク",
                    isCompleted = true,
                    reminderAtEpochMillis = 30_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            val useCase = ToggleTaskCompletionUseCase(repository, scheduler, timeProvider)

            useCase(taskId = 1L, isCompleted = false)

            assertTrue(scheduler.scheduledTasks.isEmpty())
        }
}
