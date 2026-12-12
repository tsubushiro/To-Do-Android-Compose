package com.tsubushiro.todocompose.domain.repository

import com.tsubushiro.todocompose.domain.model.Task
import kotlinx.coroutines.flow.Flow

interface TaskRepository {
    fun observeAllTasks(): Flow<List<Task>>

    suspend fun getTaskById(id: Long): Task?

    suspend fun getActiveReminderTasks(): List<Task>

    suspend fun insertTask(task: Task): Long

    suspend fun updateTask(task: Task)

    suspend fun deleteTask(id: Long)

    suspend fun updateCompletion(
        id: Long,
        isCompleted: Boolean,
        updatedAt: Long,
    )
}
