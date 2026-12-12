package com.todokanai.composepracticenew.repository

import android.util.Log
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/** 공유는 생성 중에 시작될 수 있으므로(started에 따라), 보유자는 생성 중인 자신에 묶인 함수(`::listFiles` 같은 자기 멤버 참조)가 아니라 이미 생성된 의존 객체의 함수를 [listFiles]로 넘긴다 — 그래야 생성 중에 바로 조회해도 보유자의 초기화되지 않은 필드를 읽지 않는다. */
internal class DirectoryListingNavigation(
    listingProducer: FileListFlowProducer,
    appScope: CoroutineScope,
    started: SharingStarted,
    initialPath: String?,
    listFiles: suspend (String) -> IoResult<ListedDirectory>
) {

    private companion object {
        const val TAG = "FileExplorerRepo"
    }

    private val _currentPath = MutableStateFlow(initialPath)
    val currentPath: StateFlow<String?> = _currentPath.asStateFlow()

    /** 요청마다 증가시켜 같은 경로의 요청도 서로 구분되게 하는 세대 번호. */
    private val generation = AtomicLong(0L)
    private val _listingRequest = MutableStateFlow(initialPath?.let { newRequest(it) })
    val listingRequest: StateFlow<ListingRequest?> = _listingRequest.asStateFlow()

    val directoryListing: StateFlow<DirectoryListing> =
        listingProducer.produce(
            requests = listingRequest,
            appScope = appScope,
            started = started,
            onStopped = ::refresh,
            onUnexpectedFailure = { Log.e(TAG, "목록 조회 중 예상하지 못한 오류", it) },
            listFiles = listFiles
        )

    fun navigateToResolved(resolvedPath: String) {
        _currentPath.value = resolvedPath
        _listingRequest.value = newRequest(resolvedPath)
    }

    fun refresh() {
        _listingRequest.update { current -> current?.let { newRequest(it.path) } }
    }

    private fun newRequest(path: String): ListingRequest = ListingRequest(path, generation.incrementAndGet())
}
