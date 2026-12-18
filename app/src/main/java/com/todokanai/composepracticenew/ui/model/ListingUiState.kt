package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingFailureReason

sealed interface ListingUiState {

    data object NoPath : ListingUiState

    data object Loading : ListingUiState

    data class Loaded(val items: List<FileHolderItem>, val key: ListingKey, val unreadableCount: Int, val isRefreshing: Boolean = false) : ListingUiState

    data class Failed(val reason: ListingFailureReason, val detail: UiText?) : ListingUiState
}

class ListingUiStateMapper(private val isLocalFile: Boolean) {

    private var lastLoaded: DirectoryListing.Loaded? = null
    private var lastItems: List<FileHolderItem> = emptyList()

    fun map(listing: DirectoryListing): ListingUiState = when (listing) {
        DirectoryListing.NoPath -> ListingUiState.NoPath
        is DirectoryListing.Loading -> listing.stale?.let { ListingUiState.Loaded(itemsOf(it), ListingKey.from(it.request), it.unreadableCount, isRefreshing = true) } ?: ListingUiState.Loading
        is DirectoryListing.Loaded -> ListingUiState.Loaded(itemsOf(listing), ListingKey.from(listing.request), listing.unreadableCount)
        is DirectoryListing.Failed -> ListingUiState.Failed(listing.reason, listing.failure?.let { failureTextOf(it, kind = null) })
    }

    private fun itemsOf(loaded: DirectoryListing.Loaded): List<FileHolderItem> {
        if (loaded !== lastLoaded) {
            lastItems = FileHolderItem.fromList(loaded.items, isLocalFile)
            lastLoaded = loaded
        }
        return lastItems
    }
}
