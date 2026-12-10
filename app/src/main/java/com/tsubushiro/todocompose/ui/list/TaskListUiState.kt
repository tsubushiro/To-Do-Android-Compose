package com.tsubushiro.todocompose.ui.list

import com.tsubushiro.todocompose.domain.model.Task
import java.time.LocalDate

data class TaskListUiState(
    val tasks: List<Task> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true
)

