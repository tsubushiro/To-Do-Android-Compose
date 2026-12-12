package com.tsubushiro.todocompose.fake

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeTaskRepository : TaskRepository {
    private val tasksFlow = MutableStateFlow<List<Task>>(emptyList())
    private var nextId = 1L

    override fun observeAllTasks(): Flow<List<Task>> =
        tasksFlow.map { list ->
            list.sortedWith(
                compareBy<Task> { it.isCompleted }
                    .thenByDescending { it.createdAtEpochMillis },
            )
        }

    override suspend fun getTaskById(id: Long): Task? = tasksFlow.value.firstOrNull { it.id == id }

    override suspend fun getActiveReminderTasks(): List<Task> =
        tasksFlow.value.filter { !it.isCompleted && it.reminderAtEpochMillis != null }

    override suspend fun insertTask(task: Task): Long {
        val assignedId =
            if (task.id == 0L) {
                nextId++
            } else {
                task.id.also {
                    if (it >= nextId) nextId = it + 1
                }
            }
        val saved = task.copy(id = assignedId)
        tasksFlow.value = tasksFlow.value.filterNot { it.id == assignedId } + saved
        return assignedId
    }

    override suspend fun updateTask(task: Task) {
        tasksFlow.value =
            tasksFlow.value.map { existing ->
                if (existing.id == task.id) task else existing
            }
    }

    override suspend fun deleteTask(id: Long) {
        tasksFlow.value = tasksFlow.value.filterNot { it.id == id }
    }

    override suspend fun updateCompletion(
        id: Long,
        isCompleted: Boolean,
        updatedAt: Long,
    ) {
        tasksFlow.value =
            tasksFlow.value.map { existing ->
                if (existing.id == id) {
                    existing.copy(isCompleted = isCompleted, updatedAtEpochMillis = updatedAt)
                } else {
                    existing
                }
            }
    }

    /** テスト検証用ヘルパー：現在の全件リストを直接取得 */
    fun currentTasks(): List<Task> = tasksFlow.value
}
