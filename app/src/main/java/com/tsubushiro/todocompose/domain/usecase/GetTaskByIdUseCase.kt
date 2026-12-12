package com.tsubushiro.todocompose.domain.usecase

import com.tsubushiro.todocompose.domain.model.Task
import com.tsubushiro.todocompose.domain.repository.TaskRepository
import javax.inject.Inject

class GetTaskByIdUseCase
    @Inject
    constructor(
        private val repository: TaskRepository,
    ) {
        suspend operator fun invoke(taskId: Long): Task? = repository.getTaskById(taskId)
    }
