package com.todokanai.composepracticenew.ui.model

data class SearchUiState(
    val results: List<SearchResult> = emptyList(),
    val unreadableCount: Int = 0,
    val status: SearchStatus = SearchStatus.Idle
)

data class SearchResult(val item: FileHolderItem, val location: String?)

enum class SearchStatus {
    Idle,

    Searching,

    Finished,

    LimitReached,

    NoStorage
}
