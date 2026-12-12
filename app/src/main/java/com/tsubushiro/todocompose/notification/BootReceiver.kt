package com.tsubushiro.todocompose.notification

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tsubushiro.todocompose.domain.usecase.RescheduleAllRemindersUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject
    lateinit var rescheduleAllRemindersUseCase: RescheduleAllRemindersUseCase

    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        if (!isTargetAction(action)) return

        val pendingResult: PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handleAction(action)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    /**
     * Unit Test から Hilt / goAsync / Dispatchers.IO を介さず同期的に検証できるように分離
     */
    internal suspend fun handleAction(action: String?): Boolean {
        if (!isTargetAction(action)) return false
        rescheduleAllRemindersUseCase()
        return true
    }

    private fun isTargetAction(action: String?): Boolean =
        action == Intent.ACTION_BOOT_COMPLETED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
}
