package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.repository.ProgressRepository
import kotlinx.coroutines.flow.StateFlow

class ProgressUseCase(repo: ProgressRepository) {
    val progressMap: StateFlow<Map<Int, ProgressState>> = repo.progressMap
}
