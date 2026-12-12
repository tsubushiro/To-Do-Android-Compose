package com.tsubushiro.todocompose.data.repository

import android.app.Application
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.tsubushiro.todocompose.data.local.AppDatabase
import com.tsubushiro.todocompose.data.local.dao.TaskDao
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.Task
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
// @HiltAndroidApp (ToDoApplication) との衝突を避けるためプレーンな Application を指定
@Config(sdk = [34], application = Application::class)
class TaskRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var taskDao: TaskDao
    private lateinit var repository: TaskRepositoryImpl

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .setQueryExecutor(Runnable::run)
                .setTransactionExecutor(Runnable::run)
                .build()
        taskDao = database.taskDao()
        repository = TaskRepositoryImpl(taskDao)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun updateTask_persistsSpecialCharactersAndPreventsSqlInjection() =
        runTest {
            // 1. まず通常のタスクを新規作成（旧SqliteHelperでもここは通っていた）
            val dueDate = LocalDate.of(2026, 12, 25)
            val initialTask =
                Task(
                    title = "技術書を買う",
                    notes = "メモ",
                    priority = Priority.NORMAL,
                    isCompleted = false,
                    dueDate = dueDate,
                    reminderAtEpochMillis = 1_766_000_000_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                )
            val insertedId = repository.insertTask(initialTask)

            // 2. 旧SqliteHelper.updateTask()で構文エラークラッシュしていた文字列へ更新
            val maliciousTitle = "O'Reillyの本を買う'; DROP TABLE tasks;--"
            val maliciousNotes = "メモ内の'クォート'と\"; セミコロンテスト"
            val updatedTask =
                initialTask.copy(
                    id = insertedId,
                    title = maliciousTitle,
                    notes = maliciousNotes,
                    priority = Priority.HIGH,
                    updatedAtEpochMillis = 2_000L,
                )

            repository.updateTask(updatedTask)

            // 3. クラッシュせず更新され、テーブルも破壊されずそのまま文字列として保存されていることを検証
            val loaded = repository.getTaskById(insertedId)
            requireNotNull(loaded)
            assertEquals(insertedId, loaded.id)
            assertEquals(maliciousTitle, loaded.title)
            assertEquals(maliciousNotes, loaded.notes)
            assertEquals(Priority.HIGH, loaded.priority)
            assertFalse(loaded.isCompleted)
            assertEquals(dueDate, loaded.dueDate)
            assertEquals(1_766_000_000_000L, loaded.reminderAtEpochMillis)
            assertEquals(1_000L, loaded.createdAtEpochMillis)
            assertEquals(2_000L, loaded.updatedAtEpochMillis)
        }

    @Test
    fun observeAllTasks_ordersIncompleteFirstThenCreatedAtDescending() =
        runTest {
            val idOldIncomplete =
                repository.insertTask(
                    Task(
                        title = "古い未完了",
                        isCompleted = false,
                        createdAtEpochMillis = 1_000L,
                        updatedAtEpochMillis = 1_000L,
                    ),
                )
            val idCompleted =
                repository.insertTask(
                    Task(
                        title = "新しい完了済み",
                        isCompleted = true,
                        createdAtEpochMillis = 3_000L,
                        updatedAtEpochMillis = 3_000L,
                    ),
                )
            val idNewIncomplete =
                repository.insertTask(
                    Task(
                        title = "新しい未完了",
                        isCompleted = false,
                        createdAtEpochMillis = 2_000L,
                        updatedAtEpochMillis = 2_000L,
                    ),
                )

            val tasks = repository.observeAllTasks().first()

            // 期待順: 新しい未完了(2000) -> 古い未完了(1000) -> 新しい完了済み(3000)
            assertEquals(
                listOf(idNewIncomplete, idOldIncomplete, idCompleted),
                tasks.map { it.id },
            )
        }

    @Test
    fun updateTaskAndCompletion_updatesPersistedStateCorrectly() =
        runTest {
            val id =
                repository.insertTask(
                    Task(
                        title = "初期タスク",
                        notes = "初期メモ",
                        priority = Priority.NORMAL,
                        isCompleted = false,
                        dueDate = null,
                        reminderAtEpochMillis = 50_000L,
                        createdAtEpochMillis = 1_000L,
                        updatedAtEpochMillis = 1_000L,
                    ),
                )

            // 1. タスク内容とリマインダー解除の更新
            val existing = repository.getTaskById(id)!!
            repository.updateTask(
                existing.copy(
                    title = "更新タスク",
                    priority = Priority.LOW,
                    reminderAtEpochMillis = null,
                    updatedAtEpochMillis = 2_000L,
                ),
            )

            val afterUpdate = repository.getTaskById(id)!!
            assertEquals("更新タスク", afterUpdate.title)
            assertEquals(Priority.LOW, afterUpdate.priority)
            assertNull(afterUpdate.reminderAtEpochMillis)
            assertEquals(2_000L, afterUpdate.updatedAtEpochMillis)

            // 2. 完了フラグのみの部分更新
            repository.updateCompletion(id = id, isCompleted = true, updatedAt = 3_000L)

            val afterComplete = repository.getTaskById(id)!!
            assertTrue(afterComplete.isCompleted)
            assertEquals(3_000L, afterComplete.updatedAtEpochMillis)
        }

    @Test
    fun deleteTask_removesRecordFromDatabase() =
        runTest {
            val id =
                repository.insertTask(
                    Task(
                        title = "削除対象",
                        createdAtEpochMillis = 1_000L,
                        updatedAtEpochMillis = 1_000L,
                    ),
                )

            repository.deleteTask(id)

            assertNull(repository.getTaskById(id))
            assertTrue(repository.observeAllTasks().first().isEmpty())
        }

    @Test
    fun getActiveReminderTasks_returnsOnlyIncompleteTasksWithReminder() =
        runTest {
            // 対象外1: 完了済み + リマインダーあり
            repository.insertTask(
                Task(
                    title = "完了済リマインダー",
                    isCompleted = true,
                    reminderAtEpochMillis = 20_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            // 対象外2: 未完了 + リマインダーなし
            repository.insertTask(
                Task(
                    title = "リマインダーなし",
                    isCompleted = false,
                    reminderAtEpochMillis = null,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            // 対象: 未完了 + リマインダーあり
            val targetId =
                repository.insertTask(
                    Task(
                        title = "有効リマインダー",
                        isCompleted = false,
                        reminderAtEpochMillis = 30_000L,
                        createdAtEpochMillis = 1_000L,
                        updatedAtEpochMillis = 1_000L,
                    ),
                )

            val activeReminders = repository.getActiveReminderTasks()

            assertEquals(1, activeReminders.size)
            assertEquals(targetId, activeReminders.first().id)
        }
}
