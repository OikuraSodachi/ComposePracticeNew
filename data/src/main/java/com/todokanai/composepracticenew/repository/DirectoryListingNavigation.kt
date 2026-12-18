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
