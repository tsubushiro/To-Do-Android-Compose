package com.tsubushiro.todocompose.domain.model

import java.time.LocalDate

data class Task(
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    val priority: Priority = Priority.NORMAL,
    val isCompleted: Boolean = false,
    val dueDate: LocalDate? = null,
    val reminderAtEpochMillis: Long? = null,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
