package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveTasksUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
    ) {
        operator fun invoke(): Flow<List<Task>> = repository.observeAllTasks()
    }
