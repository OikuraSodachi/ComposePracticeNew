package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.inputpolicy.ExhaustLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DirTreeStateHolder(
    private val fileNavigatorUseCase: FileNavigatorUseCase,
    scope: CoroutineScope,
    private val navigating: ExhaustLauncher
) {

    val dirTree: StateFlow<List<DirectoryItem>> = fileNavigatorUseCase.dirTree
        .map { list -> list.map { DirectoryItem(name = it.name, path = it.path) } }
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun onDirClick(entry: DirectoryItem) {
        navigating.launch { fileNavigatorUseCase.setPath(entry.path) }
    }

    fun parentOf(path: String): String? = fileNavigatorUseCase.parentOf(path)
}
