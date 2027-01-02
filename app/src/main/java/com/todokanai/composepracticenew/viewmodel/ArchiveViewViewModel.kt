package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.DefaultDispatcher
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import com.todokanai.composepracticenew.ui.model.ArchiveEntryKey
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveSelectMode
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.clickActionOf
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
import com.todokanai.composepracticenew.model.ArchiveEntryKey as DomainArchiveEntryKey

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

    private val selection = ArchiveSelectionStateHolder()

    private val reader = ArchiveViewReader(listing, folderNames, selection.state)

    val edit = ArchiveEditStateHolder(
        scope = viewModelScope,
        archivePath = archivePath,
        archiveAddUseCase = archiveAddUseCase,
        archiveEditUseCase = archiveEditUseCase,
        conflictCheckUseCase = conflictCheckUseCase,
        localNavigator = localNavigator,
        reader = reader,
        selection = selection,
        reload = { viewModelScope.launch { load() } },
    )

    val info = ArchiveInfoStateHolder(
        scope = viewModelScope,
        defaultDispatcher = defaultDispatcher,
        archiveName = archiveNameOf(),
        reader = reader,
    )

    val password = ArchivePasswordStateHolder(viewModelScope)

    private val folderState: Flow<ArchiveViewUiState> =
        combine(listing, folderNames, sortModeUseCase.sortBy) { listing, names, sortMode -> uiStateOf(listing, names, sortMode) }
            .flowOn(defaultDispatcher)

    val uiState: StateFlow<ArchiveViewUiState> =
        combine(folderState, selection.state) { state, current -> state.copy(selection = selectionOf(state.content, current)) }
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
        when (selection.state.value.mode.clickActionOf(row)) {
            ItemClickAction.TOGGLE -> selection.toggle(row.key.toDomain())
            ItemClickAction.OPEN -> openFolder(row)
            ItemClickAction.IGNORE -> {}
        }
    }

    fun startMultiSelect(anchor: ArchiveEntryRow) = selection.startMultiSelect(anchor.key.toDomain())

    fun replaceSelection(rows: List<ArchiveEntryRow>) = selection.replaceSelection(domainKeysOf(rows))

    fun submitCopy(): ArchiveEntrySelection<DomainArchiveEntryKey>? {
        val loaded = reader.contents ?: return null
        val folderPath = reader.folderPath
        return selection.takeSelected { keys ->
            keys.toNonEmptySetOrNull()?.let { ArchiveEntrySelection(archivePath, loaded.listing, folderPath, it) }
        }
    }

    fun currentFolder(): ArchiveFolderPath = reader.folderPath

    fun onBackPressed(close: () -> Unit) {
        val names = folderNames.value
        when (selection.state.value) {
            is ArchiveSelection.MultiSelect -> selection.endMultiSelect()
            is ArchiveSelection.Moving -> if (names.isEmpty()) selection.cancelMoving() else openParentFolder(names)
            ArchiveSelection.None -> if (names.isEmpty()) close() else openParentFolder(names)
        }
    }

    private fun openParentFolder(names: List<String>) {
        require(names.isNotEmpty())
        savedStateHandle[KEY_FOLDER_NAMES] = ArrayList(names.dropLast(1))
    }

    private fun openFolder(row: ArchiveEntryRow) {
        savedStateHandle[KEY_FOLDER_NAMES] = ArrayList(folderNames.value + row.name)
    }

    private fun load() {
        selection.reset()
        listing.value = ArchiveListing.Loading
        loading.launch {
            listing.value = when (val result = archiveViewUseCase.contentsOf(archivePath, password.provider)) {
                is IoResult.Success -> ArchiveListing.Loaded(result.value).also { keepFolderIn(it.contents.root) }
                is IoResult.Failure -> ArchiveListing.Failed(result)
            }
        }
    }

    private fun keepFolderIn(root: ArchiveFolder) {
        if (root.folderAt(ArchiveFolderPath(folderNames.value)) == null) savedStateHandle[KEY_FOLDER_NAMES] = ArrayList<String>()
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
            val selectedKeys = selection.keys.mapTo(HashSet(), ArchiveEntryKey::from)
            val selected = (content as? ArchiveViewContent.Loaded)?.rows.orEmpty().filter { it.key in selectedKeys }
            ArchiveViewSelection.MultiSelect(selected, selected.mapTo(HashSet()) { it.key }, edit.actionsFor(domainKeysOf(selected)))
        }
    }

    private fun domainKeysOf(rows: List<ArchiveEntryRow>): Set<DomainArchiveEntryKey> = rows.mapTo(HashSet()) { it.key.toDomain() }

    private fun loadedContentOf(root: ArchiveFolder, names: List<String>, sortMode: SortMode): ArchiveViewContent {
        val folder = root.folderAt(ArchiveFolderPath(names)) ?: return ArchiveViewContent.Loading
        return ArchiveViewContent.Loaded(ArchiveEntryRow.fromList(folder.entries.sortedWith(sortMode.comparator)))
    }

    private fun archiveNameOf(): String = File(archivePath).name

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
    val mode: ArchiveSelectMode

    data object None : ArchiveViewSelection {
        override val mode = ArchiveSelectMode.NONE
    }

    data class MultiSelect(
        val selected: List<ArchiveEntryRow>,
        val keys: Set<ArchiveEntryKey>,
        val actions: ArchiveEditActions,
    ) : ArchiveViewSelection {
        override val mode = ArchiveSelectMode.MULTI_SELECT
    }

    data object Moving : ArchiveViewSelection {
        override val mode = ArchiveSelectMode.MOVING
    }
}

sealed interface ArchiveViewContent {
    data object Loading : ArchiveViewContent

    data class Failed(val detail: UiText?) : ArchiveViewContent

    data class Loaded(val rows: List<ArchiveEntryRow>) : ArchiveViewContent
}
