package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.NoticeMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow

class FileExplorerRepositoryImpl(
    listingProducer: FileListFlowProducer,
    appScope: CoroutineScope,
    started: SharingStarted,
    fileSystems: Set<NavigableFileSystem>,
    private val pathRules: StoragePathRules,
    private val notices: OperationNoticeReporter,
    initialPath: String? = null
) : FileNavigatorRepository {

    private val router = FileSystemRouter(fileSystems)

    private val navigation = DirectoryListingNavigation(
        listingProducer, appScope, started, initialPath,
        listFiles = router::listFiles
    )

    override val currentPath: StateFlow<String?> = navigation.currentPath
    override val listingRequest: StateFlow<ListingRequest?> = navigation.listingRequest
    override val directoryListing: StateFlow<DirectoryListing> = navigation.directoryListing

    override fun refresh() = navigation.refresh()

    override suspend fun navigate(path: String): NavigateResult {
        val resolved = router.resolve(path).resolveNavigationPath(path)
        if (resolved == null) {
            notices.report(NoticeMessage.FolderUnreadable(pathRules.displayNameOf(path)))
            return NavigateResult.Rejected
        }
        navigation.navigateToResolved(resolved)
        return NavigateResult.Navigated
    }
}
