package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalTransferMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import javax.inject.Inject

data class LocalSelectionActions(val compressFolder: String?, val canUnzip: Boolean) {
    companion object {
        val None = LocalSelectionActions(compressFolder = null, canUnzip = false)
    }
}

class LocalSelectionActionRules @Inject constructor(
    private val localFileOperationUseCase: LocalFileOperationUseCase,
    private val folder: FileNavigatorUseCase,
) {
    fun actionsFor(selection: SelectionState<SelectMode.LocalOperation, LocalTransferMode>): LocalSelectionActions = when (selection) {
        is SelectionState.MultiSelect -> LocalSelectionActions(
            compressFolder = compressFolderOf(selection.selected),
            canUnzip = canUnzip(selection.selected),
        )
        SelectionState.Default, is SelectionState.Operation, is SelectionState.Receiving -> LocalSelectionActions.None
    }

    private fun compressFolderOf(selected: List<FileHolderItem>): String? = selected.firstOrNull()?.path?.let(folder::parentOf)

    private fun canUnzip(selected: List<FileHolderItem>): Boolean =
        localFileOperationUseCase.unzipTargetOf(selected.map { it.toDomain() }) != null
}
