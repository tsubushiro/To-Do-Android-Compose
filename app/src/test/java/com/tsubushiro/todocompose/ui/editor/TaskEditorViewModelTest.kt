package com.tsubushiro.todocompose.ui.editor

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.usecase.CreateTaskUseCase
import com.tsubushiro.todocompose.domain.usecase.GetTaskByIdUseCase
import com.tsubushiro.todocompose.domain.usecase.UpdateTaskUseCase
import com.tsubushiro.todocompose.fake.FakeReminderScheduler
import com.tsubushiro.todocompose.fake.FakeTaskRepository
import com.tsubushiro.todocompose.fake.FakeTimeProvider
import com.tsubushiro.todocompose.fake.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TaskEditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var repository: FakeTaskRepository
    private lateinit var scheduler: FakeReminderScheduler
    private lateinit var timeProvider: FakeTimeProvider

    @Before
    fun setUp() {
        repository = FakeTaskRepository()
        scheduler = FakeReminderScheduler()
        timeProvider = FakeTimeProvider(currentMillis = 10_000L)
    }

    private fun createViewModel(taskId: Long? = null): TaskEditorViewModel {
        val savedStateHandle =
            if (taskId != null) {
                SavedStateHandle(mapOf("taskId" to taskId))
            } else {
                SavedStateHandle()
            }
        return TaskEditorViewModel(
            savedStateHandle = savedStateHandle,
            getTaskByIdUseCase = GetTaskByIdUseCase(repository),
            createTaskUseCase = CreateTaskUseCase(repository, scheduler, timeProvider),
            updateTaskUseCase = UpdateTaskUseCase(repository, scheduler, timeProvider),
            timeProvider = timeProvider,
        )
    }

    @Test
    fun createMode_initializesWithDefaultValues() {
        val viewModel = createViewModel(taskId = null)
        val state = viewModel.uiState.value

        assertFalse(state.isEditMode)
        assertEquals("", state.title)
        assertEquals("", state.notes)
        assertEquals(Priority.NORMAL, state.priority)
        assertFalse(state.isCompleted)
        assertNull(state.dueDate)
        assertNull(state.reminderAtEpochMillis)
    }

    @Test
    fun editMode_loadsExistingTaskIntoUiState() =
        runTest {
            val dueDate = LocalDate.of(2026, 12, 31)
            repository.insertTask(
                Task(
                    id = 5L,
                    title = "年末大掃除",
                    notes = "換気扇と窓",
                    priority = Priority.HIGH,
                    isCompleted = true,
                    dueDate = dueDate,
                    reminderAtEpochMillis = 90_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )

            val viewModel = createViewModel(taskId = 5L)
            val state = viewModel.uiState.value

            assertTrue(state.isEditMode)
            assertFalse(state.isLoading)
            assertEquals("年末大掃除", state.title)
            assertEquals("換気扇と窓", state.notes)
            assertEquals(Priority.HIGH, state.priority)
            assertTrue(state.isCompleted)
            assertEquals(dueDate, state.dueDate)
            assertEquals(90_000L, state.reminderAtEpochMillis)
        }

    @Test
    fun editMode_whenTaskNotFound_emitsErrorAndNavigatesBack() =
        runTest {
            val viewModel = createViewModel(taskId = 999L)

            // UnconfinedTestDispatcher により init 内の loadTask が即完了しイベントがバッファに積まれている
            viewModel.uiEvent.test {
                val firstEvent = awaitItem()
                assertTrue(firstEvent is TaskEditorUiEvent.ShowErrorMessage)
                assertEquals(TaskEditorUiEvent.NavigateBack(showInexactAlarmNotice = false), awaitItem())
            }
        }

    @Test
    fun onSaveClick_withInvalidInputs_setsValidationErrorsAndDoesNotNavigate() =
        runTest {
            val viewModel = createViewModel(taskId = null)

            viewModel.uiEvent.test {
                // 1. タイトルが2文字未満
                viewModel.onTitleChanged("あ")
                viewModel.onSaveClick()

                assertNotNull(viewModel.uiState.value.titleError)
                assertTrue(repository.currentTasks().isEmpty())
                expectNoEvents()

                // 2. タイトル修正後に過去時刻のリマインダーを設定
                viewModel.onTitleChanged("有効なタイトル")
                viewModel.onReminderRelativeAdded(-5_000L) // 現在(10_000)より過去(5_000)
                viewModel.onSaveClick()

                assertNull(viewModel.uiState.value.titleError)
                assertNotNull(viewModel.uiState.value.reminderError)
                assertTrue(repository.currentTasks().isEmpty())
                expectNoEvents()
            }
        }

    @Test
    fun onSaveClick_createNewTaskWithExactAlarm_savesSchedulesAndNavigatesBack() =
        runTest {
            scheduler.nextScheduleResult = ReminderScheduleResult.ExactScheduled
            val viewModel = createViewModel(taskId = null)
            val dueDate = LocalDate.of(2026, 12, 24)

            viewModel.uiEvent.test {
                viewModel.onTitleChanged("ケーキ予約")
                viewModel.onNotesChanged("駅前の洋菓子店")
                viewModel.onPriorityChanged(Priority.LOW)
                viewModel.onDueDateSelected(dueDate)
                viewModel.onReminderToggled(true)
                viewModel.onReminderRelativeAdded(600_000L) // 10分後 (10_000 + 600_000 = 610_000)

                viewModel.onSaveClick()

                assertEquals(TaskEditorUiEvent.NavigateBack(showInexactAlarmNotice = false), awaitItem())
            }

            val saved = repository.currentTasks().single()
            assertEquals("ケーキ予約", saved.title)
            assertEquals("駅前の洋菓子店", saved.notes)
            assertEquals(Priority.LOW, saved.priority)
            assertEquals(dueDate, saved.dueDate)
            assertEquals(610_000L, saved.reminderAtEpochMillis)
            assertEquals(1, scheduler.scheduledTasks.size)
        }

    @Test
    fun onSaveClick_withInexactFallback_emitsNavigateBackWithNoticeFlag() =
        runTest {
            scheduler.nextScheduleResult = ReminderScheduleResult.InexactFallbackScheduled
            val viewModel = createViewModel(taskId = null)

            viewModel.uiEvent.test {
                viewModel.onTitleChanged("定例会議")
                viewModel.onReminderRelativeAdded(60_000L)

                viewModel.onSaveClick()

                assertEquals(TaskEditorUiEvent.NavigateBack(showInexactAlarmNotice = true), awaitItem())
            }
        }

    @Test
    fun onSaveClick_editTaskAndClearReminder_updatesDbAndCancelsAlarm() =
        runTest {
            repository.insertTask(
                Task(
                    id = 3L,
                    title = "旧タイトル",
                    reminderAtEpochMillis = 50_000L,
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            val viewModel = createViewModel(taskId = 3L)

            viewModel.uiEvent.test {
                viewModel.onTitleChanged("新タイトル")
                viewModel.onReminderToggled(false) // リマインダー解除

                viewModel.onSaveClick()

                assertEquals(TaskEditorUiEvent.NavigateBack(showInexactAlarmNotice = false), awaitItem())
            }

            val updated = repository.getTaskById(3L)!!
            assertEquals("新タイトル", updated.title)
            assertNull(updated.reminderAtEpochMillis)
            assertEquals(listOf(3L), scheduler.canceledTaskIds)
        }

    @Test
    fun onSaveClick_whenTaskDeletedBeforeSave_emitsErrorAndNavigatesBack() =
        runTest {
            repository.insertTask(
                Task(
                    id = 7L,
                    title = "編集中タスク",
                    createdAtEpochMillis = 1_000L,
                    updatedAtEpochMillis = 1_000L,
                ),
            )
            val viewModel = createViewModel(taskId = 7L)
            // 編集中にDBから削除された状況を再現
            repository.deleteTask(7L)

            viewModel.uiEvent.test {
                viewModel.onTitleChanged("更新しようとしたタイトル")
                viewModel.onSaveClick()

                assertTrue(awaitItem() is TaskEditorUiEvent.ShowErrorMessage)
                assertEquals(TaskEditorUiEvent.NavigateBack(showInexactAlarmNotice = false), awaitItem())
            }
        }
}
