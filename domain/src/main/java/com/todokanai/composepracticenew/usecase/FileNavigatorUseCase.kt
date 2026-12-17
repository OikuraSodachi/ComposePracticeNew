package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.PathSegment
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
class FileNavigatorUseCase(
    private val nav: FileNavigatorRepository,
    private val paths: StoragePathRules
) {
    val listing: StateFlow<DirectoryListing> = nav.directoryListing
    val dirTree: Flow<List<PathSegment>> = nav.currentPath.map { path -> path?.let(::ancestorsOf).orEmpty() }
    val currentPath: StateFlow<String?> = nav.currentPath

    suspend fun setPath(path: String): NavigateResult = nav.navigate(path)
    fun refresh() = nav.refresh()

    internal fun verifiedListing(): DirectoryListing.Loaded? {
        val listing = nav.directoryListing.value as? DirectoryListing.Loaded ?: return null
        return listing.takeIf { it.request == nav.listingRequest.value && it.isComplete }
    }

    /**
     * 현재 경로가 루트이면 [toRoot]를 호출한다.
     * @param toRoot 상위 경로가 없을 때 호출되는 콜백 — currentPath가 null이면 호출되지 않는다
     */
    suspend fun navigateBack(toRoot: () -> Unit) {
        val path = nav.currentPath.value ?: return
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
