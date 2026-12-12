package com.tsubushiro.todocompose.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.tsubushiro.todocompose.data.local.entity.TaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY is_completed ASC, created_at_epoch_millis DESC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE is_completed = 0 AND reminder_at_epoch_millis IS NOT NULL")
    suspend fun getActiveReminderTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("UPDATE tasks SET is_completed = :isCompleted, updated_at_epoch_millis = :updatedAt WHERE id = :taskId")
    suspend fun updateCompletion(
        taskId: Long,
        isCompleted: Boolean,
        updatedAt: Long,
    )
}
