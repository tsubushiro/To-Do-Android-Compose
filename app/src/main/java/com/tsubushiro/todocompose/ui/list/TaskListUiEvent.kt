package com.tsubushiro.todocompose.ui.list

sealed interface TaskListUiEvent {
    data class ShowUndoDeleteSnackbar(
        val taskTitle: String,
    ) : TaskListUiEvent
}
