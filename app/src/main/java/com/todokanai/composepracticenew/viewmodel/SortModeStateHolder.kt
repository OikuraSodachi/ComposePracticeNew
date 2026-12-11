package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class SortModeStateHolder(
    private val sortModeUseCase: SortModeUseCase,
    scope: CoroutineScope
) {

    val sortMode: StateFlow<SortMode> = sortModeUseCase.sortBy
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SortMode.BY_DEFAULT
        )

    fun onSortModeSelected(mode: SortMode) {
        sortModeUseCase.saveSortBy(mode)
    }
}
