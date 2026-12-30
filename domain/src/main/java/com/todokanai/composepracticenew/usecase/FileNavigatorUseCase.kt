package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.PathSegment
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
class FileNavigatorUseCase(
    private val nav: FileNavigatorRepository,
    private val paths: StoragePathRules
) {
    val listing: StateFlow<DirectoryListing> = nav.directoryListing
    val currentPath: String? get() = nav.listingRequest.value?.path
    val currentPathFlow: Flow<String?> = nav.listingRequest.map { it?.path }.distinctUntilChanged()
    val dirTree: Flow<List<PathSegment>> = currentPathFlow.map { path -> path?.let(::ancestorsOf).orEmpty() }

    suspend fun setPath(path: String): NavigateResult = nav.navigate(path)
    fun refresh() = nav.refresh()

    internal fun verifiedListing(): DirectoryListing.Loaded? {
        val listing = nav.directoryListing.value as? DirectoryListing.Loaded ?: return null
        return listing.takeIf { it.request == nav.listingRequest.value && it.isComplete }
    }

    /** @param toRoot 상위 경로가 없을 때만 부른다. [currentPath]가 null이면 부르지 않는다 */
    suspend fun navigateBack(toRoot: () -> Unit) {
        val path = currentPath ?: return
        val parent = paths.getParentPath(path)
        if (parent == null) toRoot() else nav.navigate(parent)
    }

    private fun ancestorsOf(path: String): List<PathSegment> =
        generateSequence(path) { paths.getParentPath(it) }
            .map { PathSegment(name = paths.displayNameOf(it), path = it) }
            .toList()
            .asReversed()

    fun parentOf(path: String): String? = paths.getParentPath(path)

    fun displayNameOf(path: String): String = paths.displayNameOf(path)
}
