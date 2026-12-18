package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ListingKey
import com.todokanai.composepracticenew.usecase.FileInfoUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import javax.inject.Inject

private const val MAX_CONCURRENT_COUNTS = 4

@HiltViewModel
class ChildCountViewModel @Inject constructor(
    private val fileInfoUseCase: FileInfoUseCase
) : ViewModel() {

    private val permits = Semaphore(MAX_CONCURRENT_COUNTS)

    private var latest: Pair<ListingKey, ListingChildCounts>? = null

    fun countsFor(listing: ListingKey): ChildCountSource = ListingSource(listing, this)

    private fun currentOf(listing: ListingKey, directory: FileHolderItem): ChildCountInfo =
        latest?.takeIf { (key, _) -> key == listing }?.second?.currentOf(directory) ?: ChildCountInfo.Loading

    private fun countOf(listing: ListingKey, directory: FileHolderItem): Flow<ChildCountInfo> = flow {
        emitAll(countsOf(listing).countOf(directory))
    }

    private fun countsOf(listing: ListingKey): ListingChildCounts {
        val latest = latest
        if (latest != null && latest.first == listing) return latest.second
        if (latest != null && latest.first.generation > listing.generation) return newCounts()
        return newCounts().also { this.latest = listing to it }
    }

    private fun newCounts(): ListingChildCounts =
        ListingChildCounts(countChildren = { fileInfoUseCase.countChildren(it.toDomain()) }, permits = permits, scope = viewModelScope)

    private data class ListingSource(val listing: ListingKey, val owner: ChildCountViewModel) : ChildCountSource {

        override fun currentOf(directory: FileHolderItem): ChildCountInfo = owner.currentOf(listing, directory)

        override fun countOf(directory: FileHolderItem): Flow<ChildCountInfo> = owner.countOf(listing, directory)
    }
}
