package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.ArchivePickerNavigator
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.ListingUiStateMapper
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.inputpolicy.ExhaustLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ArchiveAddPickerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ArchivePickerNavigator private val navigator: FileNavigatorUseCase,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val archivePath: String = checkNotNull(savedStateHandle[ArchiveViewViewModel.ARG_ARCHIVE_PATH]) { "압축 파일 경로 인자가 없다" }

    val archiveName: String = navigator.displayNameOf(archivePath)

    private val targetFolder = MutableStateFlow<ArchiveFolderPath?>(null)

    val isOpen: StateFlow<Boolean> = targetFolder
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val selection = SelectionStateHolder<Nothing, Nothing>()

    val selectionState: StateFlow<SelectionState<Nothing, Nothing>> = selection.state

    val listing: StateFlow<ListingUiState> = flow {
        val mapper = ListingUiStateMapper(StorageKind.LOCAL)
        emitAll(navigator.listing.map(mapper::map))
    }
        .flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListingUiState.NoPath)

    private val navigating = ExhaustLauncher(viewModelScope)

    val dirTreeStateHolder = DirTreeStateHolder(navigator, viewModelScope, navigating)

    init {
        navigator.listing
            .onEach { selection.followListing(it, StorageKind.LOCAL) }
            .launchIn(viewModelScope)
    }

    fun open(target: ArchiveFolderPath) {
        if (targetFolder.value != null) return
        val start = navigator.parentOf(archivePath) ?: return
        navigating.launch {
            if (navigator.setPath(start) != NavigateResult.Navigated) return@launch
            selection.reset()
            targetFolder.value = target
        }
    }

    fun close() {
        selection.reset()
        targetFolder.value = null
    }

    fun submit(): PickedEntries? {
        val target = targetFolder.value ?: return null
        val submitted = selection.submit() ?: return null
        close()
        return PickedEntries(submitted, target)
    }

    fun select(item: FileHolderItem) {
        if (selection.state.value is SelectionState.MultiSelect) selection.add(item) else tryStartMultiSelect(item)
    }

    fun deselect(item: FileHolderItem) = selection.remove(item)

    fun tryStartMultiSelect(first: FileHolderItem): Boolean {
        if (navigating.isRunning.value) return false
        selection.startMultiSelect(first)
        return true
    }

    fun replaceSelection(items: List<FileHolderItem>) = selection.replaceSelection(items)

    fun openFolder(folder: FileHolderItem) {
        navigating.launch { navigator.setPath(folder.path) }
    }

    fun retryListing() = navigator.refresh()

    fun onBackPressed() {
        if (selection.state.value is SelectionState.MultiSelect) {
            selection.reset()
            return
        }
        navigating.launch { navigator.navigateBack(toRoot = ::close) }
    }
}

class PickedEntries(val selection: SubmittedSelection, val targetFolder: ArchiveFolderPath)
