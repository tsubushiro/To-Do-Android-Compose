package com.tsubushiro.todocompose.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.tsubushiro.todocompose.domain.model.Priority
import java.time.LocalDate

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "notes", defaultValue = "''")
    val notes: String,

    @ColumnInfo(name = "priority", defaultValue = "'NORMAL'")
    val priority: Priority,

    @ColumnInfo(name = "is_completed", defaultValue = "0")
    val isCompleted: Boolean,

    @ColumnInfo(name = "due_date_epoch_day")
    val dueDate: LocalDate?,

    @ColumnInfo(name = "reminder_at_epoch_millis")
    val reminderAtEpochMillis: Long?,

    @ColumnInfo(name = "created_at_epoch_millis")
    val createdAtEpochMillis: Long,

    @ColumnInfo(name = "updated_at_epoch_millis")
    val updatedAtEpochMillis: Long
)

