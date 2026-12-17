package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.SortMode
import kotlinx.coroutines.flow.Flow

interface SortPreferenceRepository {
    /** 저장값이 없거나 알 수 없으면 [SortMode.BY_DEFAULT]. */
    val sortBy: Flow<SortMode>

    fun saveSortBy(value: SortMode)
}
