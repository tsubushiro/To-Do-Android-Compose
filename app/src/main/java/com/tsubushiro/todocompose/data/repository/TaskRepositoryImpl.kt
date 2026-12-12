package com.tsubushiro.todocompose.data.repository

import com.tsubushiro.todocompose.data.local.dao.TaskDao
import com.tsubushiro.todocompose.data.mapper.toDomain
import com.tsubushiro.todocompose.data.mapper.toEntity
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class TaskRepositoryImpl
    @Inject
    constructor(
        private val taskDao: TaskDao,
    ) : TaskRepository {
        override fun observeAllTasks(): Flow<List<Task>> =
            taskDao.observeAllTasks().map { entities -> entities.map { it.toDomain() } }

        override suspend fun getTaskById(id: Long): Task? = taskDao.getTaskById(id)?.toDomain()

        override suspend fun getActiveReminderTasks(): List<Task> =
            taskDao.getActiveReminderTasks().map { it.toDomain() }

        override suspend fun insertTask(task: Task): Long = taskDao.insertTask(task.toEntity())

        override suspend fun updateTask(task: Task) {
            taskDao.updateTask(task.toEntity())
        }

        override suspend fun deleteTask(id: Long) {
            taskDao.deleteTaskById(id)
        }

        override suspend fun updateCompletion(
            id: Long,
            isCompleted: Boolean,
            updatedAt: Long,
        ) {
            taskDao.updateCompletion(id, isCompleted, updatedAt)
        }
    }
