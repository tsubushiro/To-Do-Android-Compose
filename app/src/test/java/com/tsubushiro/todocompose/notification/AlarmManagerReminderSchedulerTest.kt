package com.tsubushiro.todocompose.notification

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AlarmManagerReminderSchedulerTest {
    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var scheduler: AlarmManagerReminderScheduler

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = shadowOf(alarmManager)
        scheduler = AlarmManagerReminderScheduler(context)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    @After
    fun tearDown() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    @Test
    fun schedule_whenExactAlarmAllowed_schedulesExactAndAllowWhileIdle() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val triggerAt = 1_766_000_000_000L
        val task = createSampleTask(id = 10L, title = "提出物確認", reminderAt = triggerAt)

        val result = scheduler.schedule(task)

        assertEquals(ReminderScheduleResult.ExactScheduled, result)
        val scheduledAlarm = shadowAlarmManager.peekNextScheduledAlarm()
        assertNotNull(scheduledAlarm)
        assertEquals(AlarmManager.RTC_WAKEUP, scheduledAlarm!!.type)
        assertEquals(triggerAt, scheduledAlarm.triggerAtTime)
        assertTrue(scheduledAlarm.allowWhileIdle)
        assertEquals(ShadowAlarmManager.WINDOW_EXACT, scheduledAlarm.windowLengthMs)

        // PendingIntent 内の Intent Extras 検証
        val intent = shadowOf(scheduledAlarm.operation).savedIntent
        assertEquals(ReminderReceiver.ACTION_SHOW_REMINDER, intent.action)
        assertEquals(10L, intent.getLongExtra(ReminderReceiver.EXTRA_TASK_ID, -1L))
        assertEquals("提出物確認", intent.getStringExtra(ReminderReceiver.EXTRA_TASK_TITLE))
        assertEquals(Priority.HIGH.name, intent.getStringExtra(ReminderReceiver.EXTRA_TASK_PRIORITY))
    }

    @Test
    fun schedule_whenExactAlarmDenied_fallsBackToInexactAndAllowWhileIdle() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val triggerAt = 1_766_000_050_000L
        val task = createSampleTask(id = 20L, title = "定例ミーティング", reminderAt = triggerAt)

        val result = scheduler.schedule(task)

        assertEquals(ReminderScheduleResult.InexactFallbackScheduled, result)
        val scheduledAlarm = shadowAlarmManager.peekNextScheduledAlarm()
        assertNotNull(scheduledAlarm)
        assertEquals(triggerAt, scheduledAlarm!!.triggerAtTime)
        assertTrue(scheduledAlarm.allowWhileIdle)
        assertEquals(ShadowAlarmManager.WINDOW_HEURISTIC, scheduledAlarm.windowLengthMs)
    }

    @Test
    fun schedule_sameTaskId_overwritesExistingAlarmWithoutDuplication() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val initialTask = createSampleTask(id = 25L, title = "旧タイトル", reminderAt = 1_766_000_000_000L)
        scheduler.schedule(initialTask)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        val updatedTask =
            initialTask.copy(
                title = "新タイトル",
                priority = Priority.LOW,
                reminderAtEpochMillis = 1_766_000_999_000L,
            )
        val result = scheduler.schedule(updatedTask)

        assertEquals(ReminderScheduleResult.ExactScheduled, result)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val scheduledAlarm = shadowAlarmManager.peekNextScheduledAlarm()!!
        assertEquals(1_766_000_999_000L, scheduledAlarm.triggerAtTime)
        val intent = shadowOf(scheduledAlarm.operation).savedIntent
        assertEquals("新タイトル", intent.getStringExtra(ReminderReceiver.EXTRA_TASK_TITLE))
        assertEquals(Priority.LOW.name, intent.getStringExtra(ReminderReceiver.EXTRA_TASK_PRIORITY))
    }

    @Test
    fun schedule_whenTaskIdInvalid_doesNotScheduleAndReturnsNotScheduled() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val unsavedTask = createSampleTask(id = 0L, reminderAt = 1_766_000_000_000L)

        val result = scheduler.schedule(unsavedTask)

        assertEquals(ReminderScheduleResult.NotScheduled, result)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun schedule_whenTaskCompletedOrNoReminder_cancelsAndReturnsNotScheduled() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val activeTask = createSampleTask(id = 30L, reminderAt = 1_766_000_000_000L, isCompleted = false)
        scheduler.schedule(activeTask)
        assertNotNull(shadowAlarmManager.peekNextScheduledAlarm())

        // 完了状態で schedule() を呼んだ場合はキャンセルされること
        val result = scheduler.schedule(activeTask.copy(isCompleted = true))

        assertEquals(ReminderScheduleResult.NotScheduled, result)
        assertNull(shadowAlarmManager.peekNextScheduledAlarm())
    }

    @Test
    fun cancel_removesScheduledAlarmAndPendingIntent() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val task = createSampleTask(id = 40L, reminderAt = 1_766_000_000_000L)
        scheduler.schedule(task)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        scheduler.cancel(40L)

        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    private fun createSampleTask(
        id: Long,
        title: String = "サンプルタスク",
        priority: Priority = Priority.HIGH,
        isCompleted: Boolean = false,
        reminderAt: Long? = null,
    ) = Task(
        id = id,
        title = title,
        notes = "",
        priority = priority,
        isCompleted = isCompleted,
        dueDate = null,
        reminderAtEpochMillis = reminderAt,
        createdAtEpochMillis = 1_000L,
        updatedAtEpochMillis = 1_000L,
    )
}
