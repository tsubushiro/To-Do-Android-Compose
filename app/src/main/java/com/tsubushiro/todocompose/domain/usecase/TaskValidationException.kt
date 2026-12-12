package com.tsubushiro.todocompose.domain.usecase

sealed class TaskValidationException(
    message: String,
) : IllegalArgumentException(message) {
    /** タイトルが空白または2文字未満（元コードの length >= 2 仕様を踏襲） */
    data object TitleTooShort : TaskValidationException("Task title must be at least 2 characters.")

    /** リマインダー時刻に現在時刻以前が指定された */
    data object ReminderInPast : TaskValidationException("Reminder time must be in the future.")

    /** 更新対象のタスクが存在しない */
    data object TaskNotFound : TaskValidationException("Task not found.")
}
