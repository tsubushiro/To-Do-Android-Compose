package com.tsubushiro.todocompose.ui.list

import app.cash.turbine.test
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.usecase.CreateTaskUseCase
import com.tsubushiro.todocompose.domain.usecase.DeleteTaskUseCase
import com.tsubushiro.todocompose.domain.usecase.ObserveTasksUseCase
import com.tsubushiro.todocompose.domain.usecase.ToggleTaskCompletionUseCase
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import com.tsubushiro.todocompose.fake.MainDispatcherRule
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TaskListViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var repository: FakeTaskRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var viewModel: TaskListViewModel

    @Before
    fun setUp() {
        repository = FakeTaskRepository()
        scheduler = FakeReminderScheduler()
        timeProvider = FakeTimeProvider(currentMillis = 10_000L)

        viewModel =
            TaskListViewModel(
                observeTasksUseCase = ObserveTasksUseCase(repository),
                toggleTaskCompletionUseCase = ToggleTaskCompletionUseCase(repository, scheduler, timeProvider),
                deleteTaskUseCase = DeleteTaskUseCase(repository, scheduler),
                createTaskUseCase = CreateTaskUseCase(repository, scheduler, timeProvider),
                timeProvider = timeProvider,
            )
    }

    @Test
    fun uiState_observesRepositoryUpdatesReactively() =
        runTest {
            viewModel.uiState.filter { !it.isLoading }.test {
                val initial = awaitItem()
                assertTrue(initial.tasks.isEmpty())
                assertFalse(initial.isLoading)

                repository.insertTask(
                    Task(
                        id = 1L,
                        title = "牛乳を買う",
                        priority = Priority.HIGH,
                        dueDate = LocalDate.of(2026, 12, 20),
                        createdAtEpochMillis = 1_000L,
                        updatedAtEpochMillis = 1_000L,
                    ),
                )

                val updated = awaitItem()
                assertEquals(1, updated.tasks.size)
                assertEquals("牛乳を買う", updated.tasks.first().title)
                assertEquals(Priority.HIGH, updated.tasks.first().priority)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onToggleComplete_marksCompletedAndCancelsReminder() =
        runTest {
            repository.insertTask(
                Task(
                    id = 1L,
                    title = "レポート作成",
                    isCompleted = false,
                    reminderAtEpochMillis = 50_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )

            viewModel.uiState.filter { !it.isLoading }.test {
                assertFalse(awaitItem().tasks.first().isCompleted)

                viewModel.onToggleComplete(taskId = 1L, isCompleted = true)

                val nextState = awaitItem()
                assertTrue(nextState.tasks.first().isCompleted)
                assertEquals(listOf(1L), scheduler.canceledTaskIds)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun onDeleteAndUndo_restoresTaskWithValidFutureReminder() =
        runTest {
            val target =
                Task(
                    id = 1L,
                    title = "会議準備",
                    notes = "資料印刷",
                    priority = Priority.HIGH,
                    isCompleted = false,
                    dueDate = LocalDate.of(2026, 12, 25),
                    reminderAtEpochMillis = 30_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                )
            repository.insertTask(target)

            viewModel.uiEvent.test {
                // 1. 削除実行 -> DBから消え、Snackbarイベントが発火
                viewModel.onDeleteTask(target)
                assertTrue(repository.currentTasks().isEmpty())
                assertEquals(listOf(1L), scheduler.canceledTaskIds)
                assertEquals(TaskListUiEvent.ShowUndoDeleteSnackbar("会議準備"), awaitItem())

                // 2. Undo実行 -> タスクと未来リマインダーが復元される
                viewModel.onUndoDelete()
                val restoredList = repository.currentTasks()
                assertEquals(1, restoredList.size)
                val restored = restoredList.first()
                assertEquals("会議準備", restored.title)
                assertEquals("資料印刷", restored.notes)
                assertEquals(Priority.HIGH, restored.priority)
                assertEquals(LocalDate.of(2026, 12, 25), restored.dueDate)
                assertEquals(30_000L, restored.reminderAtEpochMillis)
                assertEquals(1, scheduler.scheduledTasks.size)
            }
        }

    @Test
    fun onUndoDelete_whenReminderHasPassed_restoresTaskWithoutExpiredReminder() =
        runTest {
            val target =
                Task(
                    id = 1L,
                    title = "期限切れリマインダータスク",
                    isCompleted = true,
                    reminderAtEpochMillis = 15_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                )
            repository.insertTask(target)

            viewModel.onDeleteTask(target)
            // 削除後に時刻が進み、リマインダー時刻(15_000L)を過ぎた状態にする
            timeProvider.setCurrentTimeMillis(20_000L)

            viewModel.onUndoDelete()

            val restored = repository.currentTasks().first()
            assertEquals("期限切れリマインダータスク", restored.title)
            assertTrue(restored.isCompleted)
            assertNull(restored.reminderAtEpochMillis)
            assertTrue(scheduler.scheduledTasks.isEmpty())
        }
}
