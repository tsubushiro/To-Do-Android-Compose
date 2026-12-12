package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpdateTaskUseCaseTest {
    private lateinit var repository: FakeTaskRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: UpdateTaskUseCase

    @Before
    fun setUp() {
        repository = FakeTaskRepository()
        scheduler = FakeReminderScheduler()
        timeProvider = FakeTimeProvider(currentMillis = 10_000L)
        useCase = UpdateTaskUseCase(repository, scheduler, timeProvider)
    }

    @Test
    fun invoke_changeReminderTime_updatesTaskAndReschedules() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "初期タイトル",
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 5_000L,
                    updatedAtEpochMillis = 5_000L,
                ),
            )
            timeProvider.setCurrentTimeMillis(12_000L)

            val result =
                useCase(
                    taskId = 1L,
                    title = "更新後タイトル",
                    notes = "追記メモ",
                    priority = Priority.LOW,
                    isCompleted = false,
                    dueDate = null,
                    reminderAtEpochMillis = 30_000L,
                )

            assertTrue(result.isSuccess)
            assertEquals(ReminderScheduleResult.ExactScheduled, result.getOrThrow())

            val updated = repository.getTaskById(1L)!!
            assertEquals("更新後タイトル", updated.title)
            assertEquals(30_000L, updated.reminderAtEpochMillis)
            assertEquals(5_000L, updated.createdAtEpochMillis)
            assertEquals(12_000L, updated.updatedAtEpochMillis)

            assertEquals(1, scheduler.scheduledTasks.size)
            assertEquals(30_000L, scheduler.scheduledTasks.first().reminderAtEpochMillis)
        }

    @Test
    fun invoke_clearReminder_cancelsExistingAlarm() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "タスク",
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 5_000L,
                    updatedAtEpochMillis = 5_000L,
                ),
            )

            val result =
                useCase(
                    taskId = 1L,
                    title = "タスク",
                    notes = "",
                    priority = Priority.NORMAL,
                    isCompleted = false,
                    dueDate = null,
                    reminderAtEpochMillis = null,
                )

            assertEquals(ReminderScheduleResult.NotScheduled, result.getOrThrow())
            assertNull(repository.getTaskById(1L)!!.reminderAtEpochMillis)
            assertEquals(listOf(1L), scheduler.canceledTaskIds)
        }

    @Test
    fun invoke_markAsCompleted_cancelsAlarmEvenIfReminderRemainsSet() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "タスク",
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 5_000L,
                    updatedAtEpochMillis = 5_000L,
                ),
            )

            val result =
                useCase(
                    taskId = 1L,
                    title = "タスク",
                    notes = "",
                    priority = Priority.NORMAL,
                    isCompleted = true,
                    dueDate = null,
                    reminderAtEpochMillis = 20_000L,
                )

            assertEquals(ReminderScheduleResult.NotScheduled, result.getOrThrow())
            assertTrue(repository.getTaskById(1L)!!.isCompleted)
            assertEquals(listOf(1L), scheduler.canceledTaskIds)
            assertTrue(scheduler.scheduledTasks.isEmpty())
        }

    @Test
    fun invoke_titleShorterThan2Chars_failsWithTitleTooShort() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "初期タスク",
                    createdAtEpochMillis = 5_000L,
                    updatedAtEpochMillis = 5_000L,
                ),
            )

            val result =
                useCase(
                    taskId = 1L,
                    title = " a ",
                    notes = "",
                    priority = Priority.NORMAL,
                    isCompleted = false,
                    dueDate = null,
                    reminderAtEpochMillis = null,
                )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is TaskValidationException.TitleTooShort)
            assertEquals("初期タスク", repository.getTaskById(1L)!!.title)
        }

    @Test
    fun invoke_changeReminderToPastTime_failsWithReminderInPast() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "タスク",
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 5_000L,
                    updatedAtEpochMillis = 5_000L,
                ),
            )

            val result =
                useCase(
                    taskId = 1L,
                    title = "タスク",
                    notes = "",
                    priority = Priority.NORMAL,
                    isCompleted = false,
                    dueDate = null,
                    reminderAtEpochMillis = 9_999L,
                )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is TaskValidationException.ReminderInPast)
            assertEquals(20_000L, repository.getTaskById(1L)!!.reminderAtEpochMillis)
        }

    @Test
    fun invoke_titleOnlyEditWhenExistingReminderIsInPast_succeedsAndCancelsAlarm() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "旧タイトル",
                    reminderAtEpochMillis = 8_000L,
                    createdAtEpochMillis = 5_000L,
                    updatedAtEpochMillis = 5_000L,
                ),
            )

            val result =
                useCase(
                    taskId = 1L,
                    title = "新タイトル",
                    notes = "",
                    priority = Priority.NORMAL,
                    isCompleted = false,
                    dueDate = null,
                    reminderAtEpochMillis = 8_000L,
                )

            assertTrue(result.isSuccess)
            assertEquals(ReminderScheduleResult.NotScheduled, result.getOrThrow())
            assertEquals("新タイトル", repository.getTaskById(1L)!!.title)
            assertEquals(listOf(1L), scheduler.canceledTaskIds)
            assertTrue(scheduler.scheduledTasks.isEmpty())
        }

    @Test
    fun invoke_nonExistentTaskId_failsWithTaskNotFound() =
        runTest {
            val result =
                useCase(
                    taskId = 999L,
                    title = "存在しないタスク",
                    notes = "",
                    priority = Priority.NORMAL,
                    isCompleted = false,
                    dueDate = null,
                    reminderAtEpochMillis = null,
                )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is TaskValidationException.TaskNotFound)
        }
}
