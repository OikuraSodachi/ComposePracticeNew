package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.DefaultDispatcher
import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.failureTextOf
import com.todokanai.composepracticenew.usecase.ArchiveAddUseCase
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import com.todokanai.inputpolicy.LatestLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ArchiveViewViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val archiveViewUseCase: ArchiveViewUseCase,
    sortModeUseCase: SortModeUseCase,
    archiveAddUseCase: ArchiveAddUseCase,
    archiveEditUseCase: ArchiveEditUseCase,
    conflictCheckUseCase: ConflictCheckUseCase,
    localNavigator: FileNavigatorUseCase,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val archivePath: String = checkNotNull(savedStateHandle[ARG_ARCHIVE_PATH]) { "압축 파일 경로 인자가 없다" }

    private val listing = MutableStateFlow<ArchiveListing>(ArchiveListing.Loading)

    private val folderNames: StateFlow<ArrayList<String>> = savedStateHandle.getStateFlow(KEY_FOLDER_NAMES, ArrayList())

    private val selection = MutableStateFlow<ArchiveSelection>(ArchiveSelection.None)

    val edit = ArchiveEditStateHolder(
        archivePath = archivePath,
        archiveAddUseCase = archiveAddUseCase,
        archiveEditUseCase = archiveEditUseCase,
        conflictCheckUseCase = conflictCheckUseCase,
        localNavigator = localNavigator,
        loadedContents = ::loadedContents,
        folderNames = folderNames::value,
        loadedFolder = ::loadedFolder,
        selectedKeys = ::selectedKeys,
        endSelection = { selection.value = ArchiveSelection.None },
        reload = { viewModelScope.launch { load() } },
    )

    val info = ArchiveInfoStateHolder(
        scope = viewModelScope,
        defaultDispatcher = defaultDispatcher,
        archiveName = archiveNameOf(),
        folderNames = folderNames::value,
        loadedFolder = ::loadedFolder,
        selectedKeys = ::selectedKeys,
    )

    val password = ArchivePasswordStateHolder(viewModelScope)

    private val folderState: Flow<ArchiveViewUiState> =
        combine(listing, folderNames, sortModeUseCase.sortBy) { listing, names, sortMode -> uiStateOf(listing, names, sortMode) }
            .flowOn(defaultDispatcher)

    val uiState: StateFlow<ArchiveViewUiState> =
        combine(folderState, selection) { state, current -> state.copy(selection = selectionOf(state.content, current)) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                ArchiveViewUiState(archiveNameOf(), emptyList(), ArchiveViewContent.Loading, ArchiveViewSelection.None, canAdd = false)
            )

    private val loading = LatestLauncher(viewModelScope)

    init {
        load()
    }

    fun retry() = load()

    fun onRowClick(row: ArchiveEntryRow) {
        when (val current = selection.value) {
            ArchiveSelection.None, is ArchiveSelection.Moving -> openFolder(row)
            is ArchiveSelection.MultiSelect -> selection.value = current.toggled(row.key)
        }
    }

    fun startMultiSelect(anchor: ArchiveEntryRow) {
        if (selection.value == ArchiveSelection.None) selection.value = ArchiveSelection.MultiSelect(setOf(anchor.key))
    }

    fun replaceSelection(rows: List<ArchiveEntryRow>) {
        if (selection.value is ArchiveSelection.MultiSelect) selection.value = ArchiveSelection.MultiSelect(rows.mapTo(HashSet()) { it.key })
    }

    fun submitCopy(): ArchiveEntrySelection<ArchiveEntryKey>? {
        val keys = selectedKeys()?.toNonEmptySetOrNull() ?: return null
        val loaded = loadedContents() ?: return null
        selection.value = ArchiveSelection.None
        return ArchiveEntrySelection(archivePath, loaded.listing, folderNames.value.toList(), keys)
    }

    fun startMove() {
        edit.submitMove()?.let { selection.value = ArchiveSelection.Moving(it) }
    }

    fun confirmMove() {
        val moving = selection.value as? ArchiveSelection.Moving ?: return
        selection.value = ArchiveSelection.None
        edit.move(moving.selection, folderNames.value.toList())
    }

    fun cancelMove() {
        if (selection.value is ArchiveSelection.Moving) selection.value = ArchiveSelection.None
    }

    fun currentFolder(): List<String> = folderNames.value.toList()

    fun onBackPressed(close: () -> Unit) {
        val names = folderNames.value
        when (selection.value) {
            is ArchiveSelection.MultiSelect -> selection.value = ArchiveSelection.None
            is ArchiveSelection.Moving -> if (names.isEmpty()) selection.value = ArchiveSelection.None else openParentFolder(names)
            ArchiveSelection.None -> if (names.isEmpty()) close() else openParentFolder(names)
        }
    }

    private fun loadedContents(): ArchiveContents? = (listing.value as? ArchiveListing.Loaded)?.contents

    private fun loadedFolder(names: List<String>): ArchiveFolder? = loadedContents()?.root?.folderAt(names)

    private fun selectedKeys(): Set<ArchiveEntryKey>? = (selection.value as? ArchiveSelection.MultiSelect)?.keys

    private fun openParentFolder(names: List<String>) {
        require(names.isNotEmpty())
        savedStateHandle[KEY_FOLDER_NAMES] = ArrayList(names.dropLast(1))
    }

    private fun openFolder(row: ArchiveEntryRow) {
        if (row.kind != ArchiveEntryRowKind.FOLDER) return
        savedStateHandle[KEY_FOLDER_NAMES] = ArrayList(folderNames.value + row.name)
    }

    private fun load() {
        selection.value = ArchiveSelection.None
        listing.value = ArchiveListing.Loading
        loading.launch {
            listing.value = when (val result = archiveViewUseCase.contentsOf(archivePath, password.provider)) {
                is IoResult.Success -> ArchiveListing.Loaded(result.value).also { keepFolderIn(it.contents.root) }
                is IoResult.Failure -> ArchiveListing.Failed(result)
            }
        }
    }

    private fun keepFolderIn(root: ArchiveFolder) {
        if (root.folderAt(folderNames.value) == null) savedStateHandle[KEY_FOLDER_NAMES] = ArrayList<String>()
    }

    private fun uiStateOf(listing: ArchiveListing, names: List<String>, sortMode: SortMode): ArchiveViewUiState {
        val content = when (listing) {
            ArchiveListing.Loading -> ArchiveViewContent.Loading
            is ArchiveListing.Failed -> ArchiveViewContent.Failed(failureTextOf(listing.failure, kind = null))
            is ArchiveListing.Loaded -> loadedContentOf(listing.contents.root, names, sortMode)
        }
        return ArchiveViewUiState(archiveNameOf(), names, content, ArchiveViewSelection.None,
            canAdd = edit.isAddable && listing is ArchiveListing.Loaded)
    }

    private fun selectionOf(content: ArchiveViewContent, selection: ArchiveSelection): ArchiveViewSelection = when (selection) {
        ArchiveSelection.None -> ArchiveViewSelection.None
        is ArchiveSelection.Moving -> ArchiveViewSelection.Moving
        is ArchiveSelection.MultiSelect -> {
            val selected = (content as? ArchiveViewContent.Loaded)?.rows.orEmpty().filter { it.key in selection.keys }
            val keys = selected.mapTo(HashSet()) { it.key }
            ArchiveViewSelection.MultiSelect(selected, keys, edit.actionsFor(keys))
        }
    }

    private fun loadedContentOf(root: ArchiveFolder, names: List<String>, sortMode: SortMode): ArchiveViewContent {
        val folder = root.folderAt(names) ?: return ArchiveViewContent.Loading
        return ArchiveViewContent.Loaded(ArchiveEntryRow.fromList(folder.entries.sortedWith(sortMode.comparator)))
    }

    private fun archiveNameOf(): String = File(archivePath).name

    private sealed interface ArchiveListing {
        data object Loading : ArchiveListing

        data class Loaded(val contents: ArchiveContents) : ArchiveListing

        data class Failed(val failure: IoResult.Failure) : ArchiveListing
    }

    private sealed interface ArchiveSelection {
        data object None : ArchiveSelection

        data class MultiSelect(val keys: Set<ArchiveEntryKey>) : ArchiveSelection {
            fun toggled(key: ArchiveEntryKey): MultiSelect = MultiSelect(if (key in keys) keys - key else keys + key)
        }

        data class Moving(val selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>) : ArchiveSelection
    }

    companion object {
        const val ARG_ARCHIVE_PATH = "archivePath"

        private const val KEY_FOLDER_NAMES = "folderNames"
    }
}

data class ArchiveViewUiState(
    val archiveName: String,
    val folderNames: List<String>,
    val content: ArchiveViewContent,
    val selection: ArchiveViewSelection,
    val canAdd: Boolean,
)

sealed interface ArchiveViewSelection {
    data object None : ArchiveViewSelection

    data class MultiSelect(val selected: List<ArchiveEntryRow>, val keys: Set<ArchiveEntryKey>, val actions: ArchiveEditActions) : ArchiveViewSelection

    data object Moving : ArchiveViewSelection
}

sealed interface ArchiveViewContent {
    data object Loading : ArchiveViewContent

    data class Failed(val detail: UiText?) : ArchiveViewContent

    data class Loaded(val rows: List<ArchiveEntryRow>) : ArchiveViewContent
}
