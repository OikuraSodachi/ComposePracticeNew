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

/**
 * 압축 파일 내용 보기 화면의 목록 읽기·폴더 탐색·선택(복사 대상 꺼내기 포함)을 담당하고, 압축 파일 고치기([edit])·고른 항목 정보([info])·비밀번호 질문([password])을 맡은 state holder를 조립하는 ViewModel.
 * 목록은 화면이 열릴 때 한 번 읽어 두고, 폴더 이동은 읽은 트리 안에서만 한다. 지금 폴더는 [SavedStateHandle]에 이름으로 남겨 프로세스가 다시 시작돼도 이어진다.
 * 화면을 나가면 viewModelScope와 함께 읽기가 끝난다.
 * 읽지 못하면 빈 목록이 아니라 실패와 다시 시도를 보인다.
 * 선택은 항목 키([ArchiveEntryKey])로 들어, 이름이 같은 파일도 따로 고르고 정렬이 바뀌어도 이어진다. 키는 한 번 읽은 목록 안에서만 뜻이 있어, 목록을 다시 읽으면 다중 선택을 끝낸다.
 * 원격 압축 파일의 내용 보기와 항목 열기는 지원 범위 밖이다.
 * @param savedStateHandle 내비게이션 인자(압축 파일 경로)와 지금 폴더를 담는 저장 상태
 * @param sortModeUseCase 정렬 기준을 조회하는 UseCase — 파일 목록과 같은 정렬을 쓴다
 * @param localNavigator 추가·고치기가 끝난 뒤 로컬 목록(바뀐 압축 파일 크기)을 다시 조회하는 탐색 UseCase
 * @param defaultDispatcher 큰 폴더의 정렬·날짜 포맷과 고른 항목의 크기 합 계산을 메인 스레드 밖에서 할 디스패처
 */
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

    /** 루트부터 들어간 폴더 이름들. Bundle에 담기도록 ArrayList로 저장한다. */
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
        // 작업 스코프에서 불리므로 목록 읽기는 이 화면의 스코프로 넘긴다 — 화면을 이미 나갔으면 아무것도 하지 않는다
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

    /** 지금 폴더의 표시 상태(선택 제외). 선택이 바뀔 때마다 정렬·날짜 포맷을 다시 하지 않도록 선택과 따로 만든다. */
    private val folderState: Flow<ArchiveViewUiState> =
        combine(listing, folderNames, sortModeUseCase.sortBy) { listing, names, sortMode -> uiStateOf(listing, names, sortMode) }
            .flowOn(defaultDispatcher) // 큰 폴더의 정렬·날짜 포맷을 메인 스레드 밖에서 한다

    val uiState: StateFlow<ArchiveViewUiState> =
        combine(folderState, selection) { state, current -> state.copy(selection = selectionOf(state.content, current)) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                ArchiveViewUiState(archiveNameOf(), emptyList(), ArchiveViewContent.Loading, ArchiveViewSelection.None, canAdd = false, canEdit = false)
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

    /**
     * 다중 선택을 복사 대상으로 꺼내고, 같은 갱신에서 기본 모드로 되돌린다. 꺼낸 값은 고른 폴더와 목록 식별값을 함께 담아, 압축 파일이 그사이 바뀌었는지 풀 때 가릴 수 있다.
     * @return 고른 항목. 다중 선택이 아니거나 비었거나 목록을 다 읽지 않았으면 상태를 바꾸지 않고 null
     */
    fun submitCopy(): ArchiveEntrySelection? {
        val keys = selectedKeys()?.takeIf { it.isNotEmpty() } ?: return null
        val loaded = loadedContents() ?: return null
        selection.value = ArchiveSelection.None
        return ArchiveEntrySelection(archivePath, loaded.listing, folderNames.value.toList(), keys)
    }

    fun startMove() {
        edit.submitMove()?.let { selection.value = ArchiveSelection.Moving(it) }
    }

    /** 이동 모드에서 꺼낸 항목을 지금 폴더로 옮기고 기본 모드로 돌아간다. 이동 모드가 아니면 아무것도 하지 않는다 — 한 번 누르면 이동 모드를 끝내 다시 받지 않는다. */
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

    /**
     * 바깥 폴더로 간다.
     * @param names 지금 폴더 이름들. 비어 있지 않아야 한다
     */
    private fun openParentFolder(names: List<String>) {
        savedStateHandle[KEY_FOLDER_NAMES] = ArrayList(names.dropLast(1))
    }

    private fun openFolder(row: ArchiveEntryRow) {
        if (row.kind != ArchiveEntryRowKind.FOLDER) return
        savedStateHandle[KEY_FOLDER_NAMES] = ArrayList(folderNames.value + row.name)
    }

    /**
     * 목록을 읽는다. 진행 중인 읽기가 있으면 끝내고 새로 읽는다. 비밀번호는 읽기가 물을 때([ArchiveViewUseCase]) [password]로 묻는다.
     * 다중 선택과 이동 모드를 끝낸다 — 선택은 읽은 목록의 키로 들고 있어, 새로 읽은 목록에서는 같은 키가 다른 항목을 가리킬 수 있다.
     */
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

    /** 저장해 둔 지금 폴더가 [root]에 없으면(프로세스가 다시 시작되는 동안 압축 파일이 바뀜) 루트로 돌아간다. */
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
            canAdd = edit.isAddable && listing is ArchiveListing.Loaded, canEdit = edit.isEditable && listing is ArchiveListing.Loaded)
    }

    private fun selectionOf(content: ArchiveViewContent, selection: ArchiveSelection): ArchiveViewSelection = when (selection) {
        ArchiveSelection.None -> ArchiveViewSelection.None
        is ArchiveSelection.Moving -> ArchiveViewSelection.Moving
        is ArchiveSelection.MultiSelect -> {
            val selected = (content as? ArchiveViewContent.Loaded)?.rows.orEmpty().filter { it.key in selection.keys }
            ArchiveViewSelection.MultiSelect(selected, selected.mapTo(HashSet()) { it.key })
        }
    }

    /**
     * 읽은 트리에서 지금 폴더의 행들을 만든다.
     * @param names 지금 폴더 이름들
     * @return 지금 폴더의 행들. 폴더를 찾지 못하는 동안([keepFolderIn]이 루트로 돌리기 직전)은 읽는 중
     */
    private fun loadedContentOf(root: ArchiveFolder, names: List<String>, sortMode: SortMode): ArchiveViewContent {
        val folder = root.folderAt(names) ?: return ArchiveViewContent.Loading
        return ArchiveViewContent.Loaded(ArchiveEntryRow.fromList(folder.entries.sortedWith(sortMode.comparator)))
    }

    /** 화면 제목으로 쓰는 압축 파일 이름. 로컬 파일 경로이므로 java.io로 나눈다. */
    private fun archiveNameOf(): String = File(archivePath).name

    private sealed interface ArchiveListing {
        data object Loading : ArchiveListing

        data class Loaded(val contents: ArchiveContents) : ArchiveListing

        data class Failed(val failure: IoResult.Failure) : ArchiveListing
    }

    /** 선택 상태. 선택은 행이 아니라 키로 든다 — 정렬이 바뀌어 행이 새로 만들어져도 선택이 이어지도록. */
    private sealed interface ArchiveSelection {
        data object None : ArchiveSelection

        /**
         * 다중 선택. 지금 폴더 안의 항목만 담는다(다중 선택 중에는 폴더를 옮기지 않는다).
         * @param keys 선택한 항목의 키. 비어 있어도 다중 선택이다
         */
        data class MultiSelect(val keys: Set<ArchiveEntryKey>) : ArchiveSelection {
            fun toggled(key: ArchiveEntryKey): MultiSelect = MultiSelect(if (key in keys) keys - key else keys + key)
        }

        data class Moving(val selection: ArchiveEntrySelection) : ArchiveSelection
    }

    companion object {
        const val ARG_ARCHIVE_PATH = "archivePath"

        private const val KEY_FOLDER_NAMES = "folderNames"
    }
}

/**
 * 내용 보기 화면의 표시 상태.
 * @param folderNames 루트부터 들어간 폴더 이름들
 * @param canAdd 지금 폴더에 로컬 항목을 넣을 수 있는지 — 넣을 수 있는 형식이고 목록을 다 읽었을 때만 true
 * @param canEdit 항목을 고칠 수 있는지 — 고칠 수 있는 형식이고 목록을 다 읽었을 때만 true
 */
data class ArchiveViewUiState(
    val archiveName: String,
    val folderNames: List<String>,
    val content: ArchiveViewContent,
    val selection: ArchiveViewSelection,
    val canAdd: Boolean,
    val canEdit: Boolean,
)

sealed interface ArchiveViewSelection {
    data object None : ArchiveViewSelection

    data class MultiSelect(val selected: List<ArchiveEntryRow>, val keys: Set<ArchiveEntryKey>) : ArchiveViewSelection

    data object Moving : ArchiveViewSelection
}

/** 내용 보기 화면 목록 영역의 상태. 읽기 실패는 빈 폴더가 아니라 실패로 보인다. */
sealed interface ArchiveViewContent {
    data object Loading : ArchiveViewContent

    data class Failed(val detail: UiText?) : ArchiveViewContent

    data class Loaded(val rows: List<ArchiveEntryRow>) : ArchiveViewContent
}
