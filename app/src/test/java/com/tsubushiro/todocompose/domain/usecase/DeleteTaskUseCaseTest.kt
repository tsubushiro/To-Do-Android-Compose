package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeleteTaskUseCaseTest {
    @Test
    fun invoke_deletesFromRepositoryAndCancelsReminder() =
        runTest {
            val repository = FakeTaskRepository()
            val scheduler = FakeReminderScheduler()
            repository.insertTask(
                Task(
                    id = 5L,
                    title = "削除対象",
                    reminderAtEpochMillis = 50_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            val useCase = DeleteTaskUseCase(repository, scheduler)

            useCase(5L)

            assertNull(repository.getTaskById(5L))
            assertEquals(listOf(5L), scheduler.canceledTaskIds)
        }
}
