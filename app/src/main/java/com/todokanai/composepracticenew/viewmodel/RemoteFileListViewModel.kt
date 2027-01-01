package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.DefaultDispatcher
import com.todokanai.composepracticenew.di.RemoteNavigator
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.ListingUiStateMapper
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.RemoteConnectionStateUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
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
class RemoteFileListViewModel @Inject constructor(
    @RemoteNavigator private val fileNavigatorUseCase: FileNavigatorUseCase,
    sortModeUseCase: SortModeUseCase,
    private val remoteFileOperationUseCase: RemoteFileOperationUseCase,
    connectionStateUseCase: RemoteConnectionStateUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    folderNames: NewFolderNameDefaults,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    val noSession: StateFlow<Boolean> = connectionStateUseCase.connectionState
        .map(::isWithoutSession)
        .stateIn(viewModelScope, SharingStarted.Eagerly, isWithoutSession(connectionStateUseCase.connectionState.value))

    private fun isWithoutSession(state: RemoteConnectionState): Boolean = state !is RemoteConnectionState.Connected

    data class UiState(
        val listing: ListingUiState = ListingUiState.NoPath
    )

    val uiState: StateFlow<UiState> = flow {
        val mapper = ListingUiStateMapper(StorageKind.REMOTE)
        emitAll(fileNavigatorUseCase.listing.map { listing -> UiState(mapper.map(listing)) })
    }
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UiState()
        )

    private val navigating = ExhaustLauncher(viewModelScope)

    val dirTreeStateHolder = DirTreeStateHolder(fileNavigatorUseCase, viewModelScope, navigating)

    val sortModeStateHolder = SortModeStateHolder(sortModeUseCase, viewModelScope)

    fun retryListing() = fileNavigatorUseCase.refresh()

    fun openFolder(folder: FileHolderItem) {
        navigating.launch {
            fileNavigatorUseCase.setPath(folder.path)
        }
    }

    fun onBackPressed(leaveScreen: () -> Unit) {
        navigating.launch {
            fileNavigatorUseCase.navigateBack(leaveScreen)
        }
    }

    val entryNaming = EntryNamingStateHolder(
        scope = viewModelScope,
        validateEntryName = remoteFileOperationUseCase::validateEntryName,
        renameOverwriteOf = remoteFileOperationUseCase::renameOverwriteOf,
        conflictCheckUseCase = conflictCheckUseCase,
        folder = fileNavigatorUseCase,
        folderNames = folderNames,
    )

    fun onRename(selection: SubmittedItem, newName: String) {
        val item = selection.item
        entryNaming.requestRename(item, newName) { _ ->
            remoteFileOperationUseCase.renameRemote(
                path = item.path,
                newName = newName,
                onRefresh = { fileNavigatorUseCase.refresh() }
            )
        }
    }

    fun onDelete(selection: SubmittedSelection) {
        val items = selection.items
        if (items.isEmpty()) return
        remoteFileOperationUseCase.deleteRemote(
            targets = items.map { it.toDomain() },
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }

    fun onMakeDirectory(target: String, dirName: String) {
        remoteFileOperationUseCase.makeDirectoryRemote(
            parentPath = target,
            dirName = dirName,
            onRefresh = { fileNavigatorUseCase.refresh() }
        )
    }
}
