package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import kotlinx.coroutines.flow.Flow

class SortModeUseCase(private val repo: SortPreferenceRepository) {
    val sortBy: Flow<SortMode> = repo.sortBy

    fun saveSortBy(value: SortMode) = repo.saveSortBy(value)
}
