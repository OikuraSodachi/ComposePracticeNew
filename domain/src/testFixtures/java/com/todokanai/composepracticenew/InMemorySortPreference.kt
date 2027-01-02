package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import kotlinx.coroutines.flow.MutableStateFlow

class InMemorySortPreference : SortPreferenceRepository {
    override val sortBy = MutableStateFlow(SortMode.BY_DEFAULT)
    override fun saveSortBy(value: SortMode) { sortBy.value = value }
}
