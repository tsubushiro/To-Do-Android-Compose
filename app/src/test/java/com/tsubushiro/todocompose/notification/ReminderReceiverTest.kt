package com.tsubushiro.todocompose.notification

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.notification.NotificationHelper.Companion.toRequestCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReminderReceiverTest {
    private lateinit var application: Application
    private lateinit var notificationManager: NotificationManager
    private lateinit var shadowNotificationManager: ShadowNotificationManager
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var receiver: ReminderReceiver

    @Before
    fun setUp() {
        application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        notificationManager = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowNotificationManager = shadowOf(notificationManager)
        notificationHelper = NotificationHelper(application)
        notificationHelper.createNotificationChannel()

        receiver =
            ReminderReceiver().apply {
                this.notificationHelper = this@ReminderReceiverTest.notificationHelper
            }
    }

    @Test
    fun handleReceive_validReminderWithPermission_postsNotification() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val intent =
            Intent(application, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_SHOW_REMINDER
                putExtra(ReminderReceiver.EXTRA_TASK_ID, 7L)
                putExtra(ReminderReceiver.EXTRA_TASK_TITLE, "牛乳を買う")
                putExtra(ReminderReceiver.EXTRA_TASK_PRIORITY, Priority.HIGH.name)
            }

        receiver.handleReceive(intent)

        val posted = shadowNotificationManager.getNotification(7L.toRequestCode())
        assertNotNull(posted)
        assertEquals(NotificationHelper.CHANNEL_ID, posted!!.channelId)
        assertEquals("牛乳を買う", posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Priority: HIGH", posted.extras.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun handleReceive_withoutPostNotificationsPermission_doesNotPostOrCrash() {
        shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val intent =
            Intent(application, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_SHOW_REMINDER
                putExtra(ReminderReceiver.EXTRA_TASK_ID, 8L)
                putExtra(ReminderReceiver.EXTRA_TASK_TITLE, "権限なしテスト")
                putExtra(ReminderReceiver.EXTRA_TASK_PRIORITY, Priority.NORMAL.name)
            }

        receiver.handleReceive(intent)

        assertTrue(shadowNotificationManager.allNotifications.isEmpty())
    }

    @Test
    fun handleReceive_unexpectedActionOrInvalidTaskId_ignoresIntent() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        // 別アクション
        receiver.handleReceive(Intent("com.example.OTHER_ACTION"))
        // ID不正
        val invalidIdIntent =
            Intent(application, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_SHOW_REMINDER
                putExtra(ReminderReceiver.EXTRA_TASK_ID, -1L)
                putExtra(ReminderReceiver.EXTRA_TASK_TITLE, "無効ID")
            }
        receiver.handleReceive(invalidIdIntent)

        assertTrue(shadowNotificationManager.allNotifications.isEmpty())
    }
}
