package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskQueryUseCasesTest {
    @Test
    fun observeTasks_emitsTasksFromRepository() =
        runTest {
            val repository = FakeTaskRepository()
            repository.insertTask(Task(title = "タスク1", createdAtEpochMillis = 1_000L, updatedAtEpochMillis = 1_000L))
            repository.insertTask(Task(title = "タスク2", createdAtEpochMillis = 2_000L, updatedAtEpochMillis = 2_000L))
            val useCase = ObserveTasksUseCase(repository)

            val tasks = useCase().first()

            assertEquals(listOf("タスク2", "タスク1"), tasks.map { it.title })
        }

    @Test
    fun getTaskById_returnsMatchingTaskOrNull() =
        runTest {
            val repository = FakeTaskRepository()
            val id =
                repository.insertTask(
                    Task(
                        title = "検索対象",
                        createdAtEpochMillis = 1_000L,
                        updatedAtEpochMillis = 1_000L,
                    ),
                )
            val useCase = GetTaskByIdUseCase(repository)

            assertEquals("検索対象", useCase(id)?.title)
            assertNull(useCase(999L))
        }
}
