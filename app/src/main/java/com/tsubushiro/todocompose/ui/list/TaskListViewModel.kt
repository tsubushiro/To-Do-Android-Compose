package com.tsubushiro.todocompose.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.time.TimeProvider
import com.tsubushiro.todocompose.domain.usecase.CreateTaskUseCase
import com.tsubushiro.todocompose.domain.usecase.DeleteTaskUseCase
import com.tsubushiro.todocompose.domain.usecase.ObserveTasksUseCase
import com.tsubushiro.todocompose.domain.usecase.ToggleTaskCompletionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TaskListViewModel
    @Inject
    constructor(
        observeTasksUseCase: ObserveTasksUseCase,
        private val toggleTaskCompletionUseCase: ToggleTaskCompletionUseCase,
        private val deleteTaskUseCase: DeleteTaskUseCase,
        private val createTaskUseCase: CreateTaskUseCase,
        private val timeProvider: TimeProvider,
    ) : ViewModel() {
        val uiState: StateFlow<TaskListUiState> =
            observeTasksUseCase()
                .map { tasks ->
                    TaskListUiState(
                        tasks = tasks,
                        today = timeProvider.today(),
                        isLoading = false,
                    )
                }.stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000L),
                    initialValue = TaskListUiState(today = timeProvider.today(), isLoading = true),
                )

        private val _uiEvent = Channel<TaskListUiEvent>(Channel.BUFFERED)
        val uiEvent: Flow<TaskListUiEvent> = _uiEvent.receiveAsFlow()

        private var recentlyDeletedTask: Task? = null

        fun onToggleComplete(
            taskId: Long,
            isCompleted: Boolean,
        ) {
            viewModelScope.launch {
                toggleTaskCompletionUseCase(taskId, isCompleted)
            }
        }

        fun onDeleteTask(task: Task) {
            viewModelScope.launch {
                recentlyDeletedTask = task
                deleteTaskUseCase(task.id)
                _uiEvent.send(TaskListUiEvent.ShowUndoDeleteSnackbar(task.title))
            }
        }

        fun onUndoDelete() {
            val target = recentlyDeletedTask ?: return
            recentlyDeletedTask = null
            viewModelScope.launch {
                val now = timeProvider.currentTimeMillis()
                // 完了済みタスクの復元時は不要なアラーム登録を避けるためリマインダーは復元しない
                val validReminder =
                    if (target.isCompleted) {
                        null
                    } else {
                        target.reminderAtEpochMillis?.takeIf { it > now }
                    }
                createTaskUseCase(
                    title = target.title,
                    notes = target.notes,
                    priority = target.priority,
                    dueDate = target.dueDate,
                    reminderAtEpochMillis = validReminder,
                ).onSuccess { (newId, _) ->
                    if (target.isCompleted) {
                        toggleTaskCompletionUseCase(newId, true)
                    }
                }
            }
        }
    }
