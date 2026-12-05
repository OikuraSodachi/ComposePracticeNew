package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import kotlinx.coroutines.flow.Flow

/** 정렬 모드 설정의 조회 및 저장을 담당하는 UseCase. */
class SortModeUseCase(private val repo: SortPreferenceRepository) {
    val sortBy: Flow<SortMode> = repo.sortBy

    fun saveSortBy(value: SortMode) = repo.saveSortBy(value)
}
