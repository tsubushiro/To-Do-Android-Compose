package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class CreateTaskUseCaseTest {
    private lateinit var repository: FakeTaskRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: CreateTaskUseCase

    @Before
    fun setUp() {
        repository = FakeTaskRepository()
        scheduler = FakeReminderScheduler()
        timeProvider = FakeTimeProvider(currentMillis = 10_000L)
        useCase = CreateTaskUseCase(repository, scheduler, timeProvider)
    }

    @Test
    fun invoke_validTaskWithReminder_savesAndSchedulesWithInsertedId() =
        runTest {
            val dueDate = LocalDate.of(2026, 12, 20)
            val reminderAt = 20_000L

            val result =
                useCase(
                    title = "  レポート提出  ",
                    notes = "  PDF形式  ",
                    priority = Priority.HIGH,
                    dueDate = dueDate,
                    reminderAtEpochMillis = reminderAt,
                )

            assertTrue(result.isSuccess)
            val (insertedId, scheduleResult) = result.getOrThrow()
            assertEquals(1L, insertedId)
            assertEquals(ReminderScheduleResult.ExactScheduled, scheduleResult)

            // DB保存値の検証（トリム・タイムスタンプ付与）
            val saved = repository.getTaskById(1L)!!
            assertEquals("レポート提出", saved.title)
            assertEquals("PDF形式", saved.notes)
            assertEquals(Priority.HIGH, saved.priority)
            assertEquals(dueDate, saved.dueDate)
            assertEquals(reminderAt, saved.reminderAtEpochMillis)
            assertEquals(10_000L, saved.createdAtEpochMillis)
            assertEquals(10_000L, saved.updatedAtEpochMillis)

            // スケジューラへ採番済みIDで渡されたか検証
            assertEquals(1, scheduler.scheduledTasks.size)
            assertEquals(1L, scheduler.scheduledTasks.first().id)
        }

    @Test
    fun invoke_withoutReminder_doesNotScheduleAlarm() =
        runTest {
            val result = useCase(title = "買い物")

            assertTrue(result.isSuccess)
            assertEquals(ReminderScheduleResult.NotScheduled, result.getOrThrow().second)
            assertTrue(scheduler.scheduledTasks.isEmpty())
        }

    @Test
    fun invoke_titleShorterThan2Chars_failsWithTitleTooShort() =
        runTest {
            val result = useCase(title = " a ")

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is TaskValidationException.TitleTooShort)
            assertTrue(repository.currentTasks().isEmpty())
        }

    @Test
    fun invoke_reminderInPastOrNow_failsWithReminderInPast() =
        runTest {
            val resultAtNow = useCase(title = "会議", reminderAtEpochMillis = 10_000L)
            val resultInPast = useCase(title = "会議", reminderAtEpochMillis = 9_999L)

            assertTrue(resultAtNow.exceptionOrNull() is TaskValidationException.ReminderInPast)
            assertTrue(resultInPast.exceptionOrNull() is TaskValidationException.ReminderInPast)
            assertTrue(repository.currentTasks().isEmpty())
            assertTrue(scheduler.scheduledTasks.isEmpty())
        }
}
