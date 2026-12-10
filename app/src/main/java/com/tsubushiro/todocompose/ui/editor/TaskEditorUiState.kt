package com.tsubushiro.todocompose.ui.editor

import com.tsubushiro.todocompose.domain.model.Priority
import java.time.LocalDate

data class TaskEditorUiState(
    val taskId: Long? = null,
    val title: String = "",
    val notes: String = "",
    val priority: Priority = Priority.NORMAL,
    val isCompleted: Boolean = false,
    val dueDate: LocalDate? = null,
    val reminderAtEpochMillis: Long? = null,
    val titleError: String? = null,
    val reminderError: String? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false
) {
    val isEditMode: Boolean get() = taskId != null
}

