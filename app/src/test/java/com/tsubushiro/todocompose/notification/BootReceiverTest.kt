package com.tsubushiro.todocompose.notification

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.usecase.RescheduleAllRemindersUseCase
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BootReceiverTest {
    private lateinit var repository: FakeTaskRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var receiver: BootReceiver

    @Before
    fun setUp() =
        runTest {
            repository = FakeTaskRepository()
            scheduler = FakeReminderScheduler()
            timeProvider = FakeTimeProvider(currentMillis = 10_000L)

            // 対象（未完了・未来）
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "再起動後に復元されるタスク",
                    isCompleted = false,
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            // 対象外（完了済み）
            repository.insertTask(
                Task(
                    id = 2L,
                    title = "完了済みタスク",
                    isCompleted = true,
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )

            receiver =
                BootReceiver().apply {
                    rescheduleAllRemindersUseCase =
                        RescheduleAllRemindersUseCase(
                            repository = repository,
                            reminderScheduler = scheduler,
                            timeProvider = timeProvider,
                        )
                }
        }

    @Test
    fun handleAction_bootCompleted_reschedulesActiveReminders() =
        runTest {
            val handled = receiver.handleAction(Intent.ACTION_BOOT_COMPLETED)

            assertTrue(handled)
            assertEquals(listOf(1L), scheduler.scheduledTasks.map { it.id })
        }

    @Test
    fun handleAction_exactAlarmPermissionChanged_reschedulesActiveReminders() =
        runTest {
            val handled =
                receiver.handleAction(
                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
                )

            assertTrue(handled)
            assertEquals(listOf(1L), scheduler.scheduledTasks.map { it.id })
        }

    @Test
    fun handleAction_unrelatedAction_doesNothing() =
        runTest {
            val handled = receiver.handleAction(Intent.ACTION_TIMEZONE_CHANGED)

            assertFalse(handled)
            assertTrue(scheduler.scheduledTasks.isEmpty())
        }
}
