package com.tsubushiro.todocompose.domain.model

sealed interface ReminderScheduleResult {
    /** リマインダー指定なし、または解除済み */
    data object NotScheduled : ReminderScheduleResult

    /** setExactAndAllowWhileIdle() による厳密スケジュール成功 */
    data object ExactScheduled : ReminderScheduleResult

    /** SCHEDULE_EXACT_ALARM 未許可のため setAndAllowWhileIdle() にフォールバック */
    data object InexactFallbackScheduled : ReminderScheduleResult
}

