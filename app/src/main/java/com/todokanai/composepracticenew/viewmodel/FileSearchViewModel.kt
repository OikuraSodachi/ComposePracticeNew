package com.todokanai.composepracticenew.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.SearchBatch
import com.todokanai.composepracticenew.model.SearchQuery
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.LocalSelectMode
import com.todokanai.composepracticenew.ui.model.SearchResult
import com.todokanai.composepracticenew.ui.model.SearchStatus
import com.todokanai.composepracticenew.ui.model.SearchUiState
import com.todokanai.composepracticenew.ui.model.clickActionOf
import com.todokanai.composepracticenew.usecase.FileSearchUseCase
import com.todokanai.inputpolicy.LatestLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 검색은 내비게이션 destination이 아니라 이 화면 안의 상태라 백스택에 쌓이지 않는다. 목록 destination의 백스택 항목에 스코프되므로 화면 회전에도 검색과 결과가 이어진다. / 파일을 열고 돌아와도 결과가 남도록 화면 수명과 무관하게 끝까지 훑는다.
 */
@HiltViewModel
class FileSearchViewModel @Inject constructor(
    private val fileSearchUseCase: FileSearchUseCase,
    val itemOpener: LocalItemOpener,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private companion object {
        /** 검색어 입력이 이만큼 멈추면 검색을 시작한다 — 글자마다 저장소 전체를 다시 훑지 않도록 */
        const val QUERY_DEBOUNCE_MILLIS = 300L
    }

    private val _state = MutableStateFlow<SearchUiState?>(null)
    /** 검색 결과 표시 상태. null이면 검색이 닫혀 있다. */
    val state: StateFlow<SearchUiState?> = _state.asStateFlow()

    /**
     * 검색창에 입력한 그대로의 검색어. TextField에 비동기 Flow를 물리면 입력이 늦게 반영돼 커서가 튀므로 Compose 상태로 둔다.
     */
    var query by mutableStateOf("")
        private set

    private val searching = LatestLauncher(viewModelScope)

    fun open() {
        if (_state.value == null) _state.value = SearchUiState()
    }

    fun close() {
        searching.cancel()
        query = ""
        _state.value = null
    }

    /** 이전 검색어의 결과는 바로 지운다 — 다른 검색어의 결과로 보이지 않도록. */
    fun onQueryChange(text: String) {
        if (_state.value == null) return
        query = text
        searching.cancel()
        val searchQuery = SearchQuery.of(text)
        if (searchQuery == null) {
            _state.value = SearchUiState()
            return
        }
        _state.value = SearchUiState(status = SearchStatus.Searching)
        searching.launch {
            delay(QUERY_DEBOUNCE_MILLIS)
            search(searchQuery)
        }
    }

    /**
     * 파일은 열고 검색은 그대로 둔다(돌아와 다른 결과를 볼 수 있도록). / 선택 토글은 하지 않는다 — 결과는 지금 폴더 밖 항목일 수 있어 목록 선택에 넣지 않는다.
     */
    fun onResultClick(item: FileHolderItem, selectMode: LocalSelectMode) {
        when (selectMode.clickActionOf(item)) {
            ItemClickAction.OPEN ->
                if (item.isDirectory) navigateAndClose { fileSearchUseCase.openFolder(item.toDomain()) } else openFile(item)
            ItemClickAction.TOGGLE, ItemClickAction.IGNORE -> {}
        }
    }

    fun onOpenLocation(item: FileHolderItem) {
        navigateAndClose { fileSearchUseCase.openLocation(item.toDomain()) }
    }

    private suspend fun search(searchQuery: SearchQuery) {
        val batches = fileSearchUseCase.search(searchQuery)
        if (batches == null) {
            _state.update { it?.copy(status = SearchStatus.NoStorage) }
            return
        }
        accumulated(batches).collect { progress -> _state.update { it?.let { progress } } }
        _state.update { it?.let(::finished) }
    }

    /**
     * 항목마다 썸네일 URI를 만드는 비용이 있고, 모을 때마다 결과 리스트를 새로 만들므로 둘 다 메인 스레드 밖에서 한다 — 메인 스레드는 모은 상태를 넣기만 한다.
     */
    private fun accumulated(batches: Flow<SearchBatch>): Flow<SearchUiState> = batches
        .runningFold(SearchUiState(status = SearchStatus.Searching)) { acc, batch ->
            val found = FileHolderItem.fromList(batch.found, isLocalFile = true).zip(batch.found) { item, domain ->
                SearchResult(item, fileSearchUseCase.locationOf(domain))
            }
            acc.copy(
                results = acc.results + found,
                unreadableCount = acc.unreadableCount + batch.unreadable.size,
                status = if (batch.limitReached) SearchStatus.LimitReached else SearchStatus.Searching
            )
        }
        .flowOn(ioDispatcher)

    private fun finished(state: SearchUiState): SearchUiState =
        if (state.status == SearchStatus.Searching) state.copy(status = SearchStatus.Finished) else state

    private fun openFile(item: FileHolderItem) {
        viewModelScope.launch { itemOpener.open(item) }
    }

    /**
     * 거부되면 검색과 결과를 그대로 둔다 — 이동하지 못했는데 검색만 닫혀 결과를 잃고 아무 일도 없었던 것처럼 보이지 않도록. 거부는 탐색 저장소가 알린다.
     */
    private fun navigateAndClose(navigate: suspend () -> NavigateResult) {
        viewModelScope.launch {
            if (navigate() == NavigateResult.Navigated) close()
        }
    }
}
