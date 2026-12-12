package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.NoticeMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow

/** 경로 종류별 처리를 주입된 파일 시스템 집합에 맡겨, 새 스토리지 타입은 이 클래스를 고치지 않고 DI 등록만으로 더한다. 거부한 이동은 여기서 직접 알린다([notices]) — 부르는 곳마다 결과를 확인하지 않아도 거부가 알려지도록. */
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
