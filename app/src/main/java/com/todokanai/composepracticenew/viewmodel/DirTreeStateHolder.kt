package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DirTreeStateHolder(
    private val fileNavigatorUseCase: FileNavigatorUseCase,
    private val scope: CoroutineScope
) {

    val dirTree: StateFlow<List<DirectoryItem>> = fileNavigatorUseCase.dirTree
        .map { list -> list.map { DirectoryItem(name = it.name, path = it.path) } }
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun onDirClick(entry: DirectoryItem) {
        scope.launch { fileNavigatorUseCase.setPath(entry.path) }
    }

    fun parentOf(path: String): String? = fileNavigatorUseCase.parentOf(path)
}
