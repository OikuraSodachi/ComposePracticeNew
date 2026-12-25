package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.DataConverter
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingFailureReason
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.data.FileEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

class FileListFlowProducer @Inject constructor(
    private val converter: DataConverter,
    private val sortPreference: SortPreferenceRepository
) {
    fun produce(
        requests: StateFlow<ListingRequest?>,
        appScope: CoroutineScope,
        started: SharingStarted,
        onStopped: () -> Unit,
        onUnexpectedFailure: (Throwable) -> Unit,
        listFiles: suspend (String) -> IoResult<ListedDirectory>
    ): StateFlow<DirectoryListing> {
        val fetchStates = fetchStatesOf(requests, onUnexpectedFailure, listFiles).onCompletion { onStopped() }
        return sortedListingsOf(fetchStates)
            .stateIn(scope = appScope, started = started, initialValue = DirectoryListing.NoPath)
    }

    private fun sortedListingsOf(fetchStates: Flow<FetchState>): Flow<DirectoryListing> = flow {
        var lastSorted: SortedFetch? = null
        combine(fetchStates, sortPreference.sortBy) { state, sortMode -> state to sortMode }.collect { (state, sortMode) ->
            val sortedLoaded = { fetched: FetchState.Fetched ->
                lastSorted?.takeIf { it.fetched === fetched && it.sortMode == sortMode }?.loaded
                    ?: loadedOf(fetched, sortMode).also { lastSorted = SortedFetch(fetched, sortMode, it) }
            }
            emit(listingOf(state, sortedLoaded))
        }
    }

    @Suppress("OPT_IN_USAGE")
    private fun fetchStatesOf(
        requests: StateFlow<ListingRequest?>,
        onUnexpectedFailure: (Throwable) -> Unit,
        listFiles: suspend (String) -> IoResult<ListedDirectory>
    ): Flow<FetchState> {
        val lastState = AtomicReference<FetchState>(FetchState.NoPath)
        return flow {
            val states = requests
                .flatMapLatest { request -> fetch(request, onUnexpectedFailure, listFiles) }
                .scan(lastState.get(), ::withStale)
                .drop(1)
                .onEach { lastState.set(it) }
            emitAll(states)
        }
    }

    private fun fetch(
        request: ListingRequest?,
        onUnexpectedFailure: (Throwable) -> Unit,
        listFiles: suspend (String) -> IoResult<ListedDirectory>
    ): Flow<FetchState> = flow {
        if (request == null) {
            emit(FetchState.NoPath)
            return@flow
        }
        emit(FetchState.Fetching(request))
        emit(load(request, onUnexpectedFailure, listFiles))
    }

    private suspend fun load(
        request: ListingRequest,
        onUnexpectedFailure: (Throwable) -> Unit,
        listFiles: suspend (String) -> IoResult<ListedDirectory>
    ): FetchState {
        val result = try {
            listFiles(request.path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onUnexpectedFailure(e)
            return FetchState.FetchFailed(request, ListingFailureReason.UNEXPECTED, failure = null)
        }
        return when (result) {
            is IoResult.Success -> FetchState.Fetched(request, result.value.entries, result.value.unreadable)
            is IoResult.Failure -> FetchState.FetchFailed(request, failureReasonOf(result), result)
        }
    }

    private fun withStale(previous: FetchState, next: FetchState): FetchState {
        if (next !is FetchState.Fetching) return next
        val stale = when (previous) {
            is FetchState.Fetched -> previous
            is FetchState.Fetching -> previous.stale
            else -> null
        }
        return next.copy(stale = stale?.takeIf { it.request.path == next.request.path })
    }

    private fun listingOf(state: FetchState, loadedOf: (FetchState.Fetched) -> DirectoryListing.Loaded): DirectoryListing =
        when (state) {
            FetchState.NoPath -> DirectoryListing.NoPath
            is FetchState.Fetching -> DirectoryListing.Loading(state.request, state.stale?.let(loadedOf))
            is FetchState.Fetched -> loadedOf(state)
            is FetchState.FetchFailed -> DirectoryListing.Failed(state.request, state.reason, state.failure)
        }

    private fun loadedOf(fetched: FetchState.Fetched, sortMode: SortMode): DirectoryListing.Loaded =
        DirectoryListing.Loaded(fetched.request, converter.fileHolderItemList(fetched.entries, sortMode), fetched.unreadable)

    private fun failureReasonOf(failure: IoResult.Failure): ListingFailureReason = when (failure) {
        is IoResult.ConnectionLost -> ListingFailureReason.CONNECTION_LOST
        is IoResult.ItemFailed, is IoResult.PartiallyFailed -> ListingFailureReason.UNREADABLE
    }

    private class SortedFetch(val fetched: FetchState.Fetched, val sortMode: SortMode, val loaded: DirectoryListing.Loaded)

    private sealed interface FetchState {

        data object NoPath : FetchState

        data class Fetching(val request: ListingRequest, val stale: Fetched? = null) : FetchState

        data class Fetched(val request: ListingRequest, val entries: List<FileEntry>, val unreadable: List<FailureReason>) : FetchState

        data class FetchFailed(val request: ListingRequest, val reason: ListingFailureReason, val failure: IoResult.Failure?) : FetchState
    }
}
