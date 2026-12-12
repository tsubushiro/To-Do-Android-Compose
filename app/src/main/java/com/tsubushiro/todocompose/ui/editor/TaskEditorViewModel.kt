package com.tsubushiro.todocompose.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.tsubushiro.todocompose.domain.model.Priority
import com.tsubushiro.todocompose.domain.model.ReminderScheduleResult
import com.tsubushiro.todocompose.domain.time.TimeProvider
import com.tsubushiro.todocompose.domain.usecase.CreateTaskUseCase
import com.tsubushiro.todocompose.domain.usecase.GetTaskByIdUseCase
import com.tsubushiro.todocompose.domain.usecase.TaskValidationException
import com.tsubushiro.todocompose.domain.usecase.UpdateTaskUseCase
import com.tsubushiro.todocompose.ui.navigation.ToDoRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class TaskEditorViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val getTaskByIdUseCase: GetTaskByIdUseCase,
        private val createTaskUseCase: CreateTaskUseCase,
        private val updateTaskUseCase: UpdateTaskUseCase,
        private val timeProvider: TimeProvider,
    ) : ViewModel() {
        private val route: ToDoRoute.TaskEditor = savedStateHandle.toRoute()
        private val targetTaskId: Long? = route.taskId

        private val _uiState =
            MutableStateFlow(
                TaskEditorUiState(
                    taskId = targetTaskId,
                    isLoading = targetTaskId != null,
                ),
            )
        val uiState: StateFlow<TaskEditorUiState> = _uiState.asStateFlow()

        private val _uiEvent = Channel<TaskEditorUiEvent>(Channel.BUFFERED)
        val uiEvent: Flow<TaskEditorUiEvent> = _uiEvent.receiveAsFlow()

        init {
            if (targetTaskId != null) {
                loadTask(targetTaskId)
            }
        }

        private fun loadTask(id: Long) {
            viewModelScope.launch {
                val task = getTaskByIdUseCase(id)
                if (task != null) {
                    _uiState.update {
                        it.copy(
                            title = task.title,
                            notes = task.notes,
                            priority = task.priority,
                            isCompleted = task.isCompleted,
                            dueDate = task.dueDate,
                            reminderAtEpochMillis = task.reminderAtEpochMillis,
                            isLoading = false,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = false) }
                    _uiEvent.send(TaskEditorUiEvent.ShowErrorMessage("対象のタスクが見つかりませんでした"))
                    _uiEvent.send(TaskEditorUiEvent.NavigateBack())
                }
            }
        }

        fun onTitleChanged(newTitle: String) {
            _uiState.update {
                it.copy(title = newTitle, titleError = null)
            }
        }

        fun onNotesChanged(newNotes: String) {
            _uiState.update { it.copy(notes = newNotes) }
        }

        fun onPriorityChanged(newPriority: Priority) {
            _uiState.update { it.copy(priority = newPriority) }
        }

        fun onCompletedChanged(completed: Boolean) {
            _uiState.update { it.copy(isCompleted = completed) }
        }

        fun onDueDateSelected(date: LocalDate?) {
            _uiState.update { it.copy(dueDate = date) }
        }

        fun onReminderToggled(enabled: Boolean) {
            if (enabled) {
                // デフォルトで1時間後を仮セット（既存値があれば維持）
                val defaultReminder =
                    _uiState.value.reminderAtEpochMillis
                        ?: (timeProvider.currentTimeMillis() + 60 * 60 * 1000L)
                _uiState.update {
                    it.copy(reminderAtEpochMillis = defaultReminder, reminderError = null)
                }
            } else {
                _uiState.update {
                    it.copy(reminderAtEpochMillis = null, reminderError = null)
                }
            }
        }

        fun onReminderRelativeAdded(offsetMillis: Long) {
            val targetMillis = timeProvider.currentTimeMillis() + offsetMillis
            _uiState.update {
                it.copy(reminderAtEpochMillis = targetMillis, reminderError = null)
            }
        }

        fun onReminderDateSelected(date: LocalDate) {
            val zone = timeProvider.zoneId()
            val currentTime =
                _uiState.value.reminderAtEpochMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalTime()
                } ?: LocalTime.of(9, 0)

            val updatedMillis =
                LocalDateTime
                    .of(date, currentTime)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

            _uiState.update {
                it.copy(reminderAtEpochMillis = updatedMillis, reminderError = null)
            }
        }

        fun onReminderTimeSelected(
            hour: Int,
            minute: Int,
        ) {
            val zone = timeProvider.zoneId()
            val currentDate =
                _uiState.value.reminderAtEpochMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
                } ?: timeProvider.today()

            val updatedMillis =
                LocalDateTime
                    .of(currentDate, LocalTime.of(hour, minute))
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

            _uiState.update {
                it.copy(reminderAtEpochMillis = updatedMillis, reminderError = null)
            }
        }

        fun onSaveClick() {
            val current = _uiState.value
            if (current.isSaving) return

            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, titleError = null, reminderError = null) }

                val scheduleResult: Result<ReminderScheduleResult> =
                    if (current.taskId == null) {
                        createTaskUseCase(
                            title = current.title,
                            notes = current.notes,
                            priority = current.priority,
                            dueDate = current.dueDate,
                            reminderAtEpochMillis = current.reminderAtEpochMillis,
                        ).map { (_, result) -> result }
                    } else {
                        updateTaskUseCase(
                            taskId = current.taskId,
                            title = current.title,
                            notes = current.notes,
                            priority = current.priority,
                            isCompleted = current.isCompleted,
                            dueDate = current.dueDate,
                            reminderAtEpochMillis = current.reminderAtEpochMillis,
                        )
                    }

                scheduleResult
                    .onSuccess { result ->
                        _uiState.update { it.copy(isSaving = false) }
                        _uiEvent.send(
                            TaskEditorUiEvent.NavigateBack(
                                showInexactAlarmNotice = result is ReminderScheduleResult.InexactFallbackScheduled,
                            ),
                        )
                    }.onFailure { error ->
                        when (error) {
                            is TaskValidationException.TitleTooShort -> {
                                _uiState.update { state ->
                                    state.copy(
                                        isSaving = false,
                                        titleError = "タイトルは2文字以上で入力してください",
                                    )
                                }
                            }
                            is TaskValidationException.ReminderInPast -> {
                                _uiState.update { state ->
                                    state.copy(
                                        isSaving = false,
                                        reminderError = "リマインダーは現在より未来の日時を指定してください",
                                    )
                                }
                            }
                            is TaskValidationException.TaskNotFound -> {
                                _uiState.update { it.copy(isSaving = false) }
                                _uiEvent.send(TaskEditorUiEvent.ShowErrorMessage("対象のタスクが見つかりませんでした"))
                                _uiEvent.send(TaskEditorUiEvent.NavigateBack())
                            }
                            else -> {
                                _uiState.update { it.copy(isSaving = false) }
                                _uiEvent.send(TaskEditorUiEvent.ShowErrorMessage("保存に失敗しました"))
                            }
                        }
                    }
            }
        }
    }
