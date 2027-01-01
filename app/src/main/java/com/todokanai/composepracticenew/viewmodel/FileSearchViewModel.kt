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
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.ui.model.clickActionOf
import com.todokanai.composepracticenew.usecase.FileSearchUseCase
import com.todokanai.inputpolicy.ExhaustLauncher
import com.todokanai.inputpolicy.LatestLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class FileSearchViewModel @Inject constructor(
    private val fileSearchUseCase: FileSearchUseCase,
    val itemOpener: LocalItemOpener,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    private companion object {
        const val QUERY_DEBOUNCE_MILLIS = 300L
    }

    private val _state = MutableStateFlow<SearchUiState?>(null)
    val state: StateFlow<SearchUiState?> = _state.asStateFlow()

    var query by mutableStateOf("")
        private set

    private val searching = LatestLauncher(viewModelScope)

    private var navigation: Job? = null

    fun open() {
        if (_state.value == null) _state.value = SearchUiState()
    }

    fun close() {
        navigation?.cancel()
        reset()
    }

    private fun reset() {
        searching.cancel()
        query = ""
        _state.value = null
    }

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

    fun onResultClick(item: FileHolderItem, selectMode: LocalSelectMode, navigating: ExhaustLauncher) {
        when (selectMode.clickActionOf(item)) {
            ItemClickAction.OPEN ->
                if (item.isDirectory) navigateAndClose(navigating) { fileSearchUseCase.openFolder(item.toDomain()) } else openFile(item, navigating)
            ItemClickAction.TOGGLE, ItemClickAction.IGNORE -> {}
        }
    }

    fun onOpenLocation(location: String, navigating: ExhaustLauncher) {
        navigateAndClose(navigating) { fileSearchUseCase.openLocation(location) }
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

    private fun accumulated(batches: Flow<SearchBatch>): Flow<SearchUiState> = batches
        .runningFold(SearchUiState(status = SearchStatus.Searching)) { acc, batch ->
            val found = FileHolderItem.fromList(batch.found, StorageKind.LOCAL).zip(batch.found) { item, domain ->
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

    private fun openFile(item: FileHolderItem, navigating: ExhaustLauncher) {
        navigating.launch { itemOpener.open(item) }
    }

    private fun navigateAndClose(navigating: ExhaustLauncher, navigate: suspend () -> NavigateResult) {
        val started = navigating.launch {
            if (navigate() == NavigateResult.Navigated) reset()
        }
        if (started != null) navigation = started
    }
}
