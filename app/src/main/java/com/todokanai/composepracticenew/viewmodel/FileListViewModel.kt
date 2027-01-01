package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.ListingUiStateMapper
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import com.todokanai.inputpolicy.ExhaustLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class FileListViewModel @Inject constructor(
    private val fileNavigatorUseCase: FileNavigatorUseCase,
    val itemOpener: LocalItemOpener,
    sortModeUseCase: SortModeUseCase,
    private val localFileOperationUseCase: LocalFileOperationUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    folderNames: NewFolderNameDefaults,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    data class UiState(
        val listing: ListingUiState = ListingUiState.NoPath
    )

    val uiState: StateFlow<UiState> = flow {
        val mapper = ListingUiStateMapper(StorageKind.LOCAL)
        emitAll(fileNavigatorUseCase.listing.map { listing -> UiState(mapper.map(listing)) })
    }
        .flowOn(ioDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState()
        )

    val sortModeStateHolder = SortModeStateHolder(sortModeUseCase, viewModelScope)

    val navigating = ExhaustLauncher(viewModelScope)

    val dirTreeStateHolder = DirTreeStateHolder(fileNavigatorUseCase, viewModelScope, navigating)

    val entryNaming = EntryNamingStateHolder(
        scope = viewModelScope,
        validateEntryName = localFileOperationUseCase::validateEntryName,
        renameOverwriteOf = localFileOperationUseCase::renameOverwriteOf,
        conflictCheckUseCase = conflictCheckUseCase,
        folder = fileNavigatorUseCase,
        folderNames = folderNames,
    )

    val archiveNaming = ArchiveNaming(
        validateArchiveName = localFileOperationUseCase::validateArchiveName,
        conflictCheckUseCase = conflictCheckUseCase,
        folder = fileNavigatorUseCase,
    )

    fun newFolder(target: String, name: String) {
        localFileOperationUseCase.makeDirectory(
            parentPath = target,
            name = name,
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

    fun retryListing() = fileNavigatorUseCase.refresh()

    fun onBackPressed() {
        navigating.launch {
            fileNavigatorUseCase.navigateBack(toRoot = {})
        }
    }

    fun tryStartSelection(start: () -> Unit): Boolean {
        if (navigating.isRunning.value) return false
        start()
        return true
    }

    fun openItem(selected: FileHolderItem) {
        navigating.launch { itemOpener.open(selected) }
    }

    fun requestConfirm(selection: SubmittedSelection, mode: SelectMode.LocalOperation) {
        val destPath = fileNavigatorUseCase.currentPath ?: return
        val targets = selection.items.mapTo(LinkedHashSet()) { it.path }
        val onRefresh: suspend () -> Unit = { fileNavigatorUseCase.refresh() }
        when (mode) {
            SelectMode.LocalOperation.Copy -> localFileOperationUseCase.copy(targets, destPath, onRefresh)
            SelectMode.LocalOperation.Move -> localFileOperationUseCase.move(targets, destPath, onRefresh)
            SelectMode.LocalOperation.Unzip -> unzip(selection, destPath, ExtractLayout.IntoArchiveFolder, onRefresh)
            SelectMode.LocalOperation.UnzipHere -> unzip(selection, destPath, ExtractLayout.IntoDestination, onRefresh)
        }
    }

    private fun unzip(selection: SubmittedSelection, destPath: String, layout: ExtractLayout, onRefresh: suspend () -> Unit) {
        val target = localFileOperationUseCase.unzipTargetOrReject(selection.items.map { it.toDomain() }) ?: return
        localFileOperationUseCase.unzip(target, destPath, layout, onRefresh)
    }

    fun compress(selection: SubmittedSelection, folder: String, name: String, password: String?) {
        val targets = selection.items.map { it.path }.toSet()
        localFileOperationUseCase.compress(
            files = targets,
            parentPath = folder,
            name = name,
            format = archiveNaming.format,
            password = password?.let(::ArchivePassword),
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

    fun rename(selection: SubmittedItem, name: String) {
        val item = selection.item
        entryNaming.requestRename(item, name) { onNameTaken ->
            localFileOperationUseCase.rename(
                path = item.path,
                newName = name,
                onNameTaken = onNameTaken,
                onRefresh = { fileNavigatorUseCase.refresh() }
            )
        }
    }

    fun delete(selection: SubmittedSelection) {
        localFileOperationUseCase.delete(
            files = selection.items.mapTo(LinkedHashSet()) { it.path },
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

}
