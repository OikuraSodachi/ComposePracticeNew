package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import kotlinx.coroutines.flow.MutableStateFlow

class FakeFileNavigator : FileNavigatorRepository, StoragePathRules {
    override val listingRequest = MutableStateFlow<ListingRequest?>(null)
    override val directoryListing = MutableStateFlow<DirectoryListing>(DirectoryListing.NoPath)
    private var generation = 0L

    fun moveTo(path: String): ListingRequest = ListingRequest(path, ++generation).also { listingRequest.value = it }

    override suspend fun navigate(path: String) = NavigateResult.Navigated
    var refreshCount = 0
        private set

    override fun refresh() { refreshCount++ }
    override fun getParentPath(path: String): String? = null
    override fun displayNameOf(path: String): String = path.substringAfterLast('/').ifEmpty { path }
}
