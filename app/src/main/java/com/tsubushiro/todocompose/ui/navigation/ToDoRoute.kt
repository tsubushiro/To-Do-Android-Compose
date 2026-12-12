package com.tsubushiro.todocompose.ui.navigation

import kotlinx.serialization.Serializable

sealed interface ToDoRoute {
    @Serializable
    data object TaskList : ToDoRoute

    /** taskId == null の場合は新規作成、非 null の場合は既存タスク編集 */
    @Serializable
    data class TaskEditor(
        val taskId: Long? = null,
    ) : ToDoRoute
}
