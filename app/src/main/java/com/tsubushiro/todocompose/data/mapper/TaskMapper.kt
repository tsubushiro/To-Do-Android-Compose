package com.tsubushiro.todocompose.data.mapper

import com.tsubushiro.todocompose.data.local.entity.TaskEntity
import com.tsubushiro.todocompose.domain.model.Task

fun TaskEntity.toDomain(): Task =
    Task(
        id = id,
        title = title,
        notes = notes,
        priority = priority,
        isCompleted = isCompleted,
        dueDate = dueDate,
        reminderAtEpochMillis = reminderAtEpochMillis,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )

fun Task.toEntity(): TaskEntity =
    TaskEntity(
        id = id,
        title = title,
        notes = notes,
        priority = priority,
        isCompleted = isCompleted,
        dueDate = dueDate,
        reminderAtEpochMillis = reminderAtEpochMillis,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
    )
