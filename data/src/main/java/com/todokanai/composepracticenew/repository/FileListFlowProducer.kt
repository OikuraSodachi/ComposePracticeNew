package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.DataConverter
import com.todokanai.composepracticenew.model.DirectoryListing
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

/**
 * 조회는 요청이 바뀔 때만 하고, 정렬은 조회한 항목 위에 적용하므로 정렬 기준만 바뀌면 다시 조회하지 않는다.
 */
class FileListFlowProducer @Inject constructor(
    private val converter: DataConverter,
    private val sortPreference: SortPreferenceRepository
) {
    /** [onSharingStopped]는 멈춘 동안 남아 있는 마지막 목록이 현재 요청의 목록으로 쓰이지 않도록 보유자가 요청을 새로 바꾸는 데 쓴다. */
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

    /** 같은 조회 결과를 같은 기준으로 이미 정렬했으면 그 결과를 재사용한다 — 다시 조회하는 동안 직전 목록을 다시 정렬하지 않고, 이미 방출한 [DirectoryListing.Loaded]와 같은 인스턴스가 되어 하위 소비자도 변환을 건너뛸 수 있도록. */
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

    /** 공유가 다시 시작되면 멈추기 전 마지막 상태부터 이어 누적한다 — 같은 경로를 다시 조회하는 동안에도 직전 목록을 표시하도록. */
    @Suppress("OPT_IN_USAGE")
    private fun fetchStatesOf(
        requests: StateFlow<ListingRequest?>,
        onUnexpectedFailure: (Throwable) -> Unit,
        listFiles: suspend (String) -> IoResult<ListedDirectory>
    ): Flow<FetchState> {
        // 공유가 멈췄다 다시 시작될 때 이어 누적할 마지막 상태 — 이전 공유가 완전히 끝난 뒤에만 읽힌다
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

    /**
     * [request]의 목록을 조회해 결과 상태로 바꾼다. 조회 실패는 빈 목록이 아니라 실패 상태가 된다.
     * 조회 실패는 결과로 오므로, 예외는 구현 오류다. 이 함수는 공유 Flow에서 요청마다의 실패를 상태로 바꾸는 유일한 경계이며,
     * 예외도 실패 상태로 바꿔 기록한다 — 전파하면 공유 Flow의 상위 수집이 끝나 이후 이동·새로고침이 반영되지 않는다.
     * @param onUnexpectedFailure 조회 중 던져진 예외(구현 오류)를 기록하는 함수
     * @return 조회 성공이면 [FetchState.Fetched], 실패면 [FetchState.FetchFailed]
     */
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
            // 내부 예외 메시지는 사용자에게 의미가 없으므로 화면 상세에 싣지 않고 기록만 한다
            onUnexpectedFailure(e)
            return FetchState.FetchFailed(request, ListingFailureReason.UNEXPECTED, failure = null)
        }
        return when (result) {
            is IoResult.Success -> FetchState.Fetched(request, result.value.entries, result.value.unreadableCount)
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
        DirectoryListing.Loaded(fetched.request, converter.fileHolderItemList(fetched.entries, sortMode), fetched.unreadableCount)

    private fun failureReasonOf(failure: IoResult.Failure): ListingFailureReason = when (failure) {
        is IoResult.ConnectionLost -> ListingFailureReason.CONNECTION_LOST
        is IoResult.ItemFailed, is IoResult.PartiallyFailed -> ListingFailureReason.UNREADABLE
    }

    /** 마지막으로 정렬한 조회 결과. 같은 조회 결과·기준이면 정렬을 다시 하지 않고 [loaded]를 재사용한다. */
    private class SortedFetch(val fetched: FetchState.Fetched, val sortMode: SortMode, val loaded: DirectoryListing.Loaded)

    /** 정렬을 적용하기 전의 조회 상태. 조회한 항목을 그대로 보관해 정렬 기준이 바뀌어도 다시 조회하지 않게 한다. */
    private sealed interface FetchState {

        data object NoPath : FetchState

        data class Fetching(val request: ListingRequest, val stale: Fetched? = null) : FetchState

        data class Fetched(val request: ListingRequest, val entries: List<FileEntry>, val unreadableCount: Int) : FetchState

        data class FetchFailed(val request: ListingRequest, val reason: ListingFailureReason, val failure: IoResult.Failure?) : FetchState
    }
}
