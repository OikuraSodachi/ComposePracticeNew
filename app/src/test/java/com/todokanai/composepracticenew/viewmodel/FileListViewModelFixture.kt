package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ExactNameMatching
import com.todokanai.composepracticenew.FixedMessages
import com.todokanai.composepracticenew.GrantedProtection
import com.todokanai.composepracticenew.InMemorySortPreference
import com.todokanai.composepracticenew.NoOpFailureRecorder
import com.todokanai.composepracticenew.NoOpNotifier
import com.todokanai.composepracticenew.NoStorageNameRules
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.RecordingProgressReporter
import com.todokanai.composepracticenew.UnexpectedQuestions
import com.todokanai.composepracticenew.ViewableArchives
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.FileLauncher
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import com.todokanai.composepracticenew.usecase.OpenFileUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.reflect.Proxy

internal fun fileListViewModel(nav: GatedLocalNavigator, launcher: FileLauncher, dispatcher: CoroutineDispatcher): FileListViewModel {
    val notices = RecordingOperationNotices()
    val orchestrator = FileOperationOrchestrator(
        NoOpNotifier, RecordingProgressReporter(), notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, CoroutineScope(dispatcher)
    )
    return FileListViewModel(
        FileNavigatorUseCase(nav, nav),
        LocalItemOpener(OpenFileUseCase(nav, launcher, notices), ArchiveViewUseCase(ViewableArchives())),
        SortModeUseCase(InMemorySortPreference()),
        LocalFileOperationUseCase(orchestrator, notices, unexpectedFileActions(), FileNameUseCase(NoStorageNameRules), nav),
        ConflictCheckUseCase(notices, ExactNameMatching),
        FixedMessages,
        dispatcher
    )
}

private fun unexpectedFileActions(): FileActionRepository =
    Proxy.newProxyInstance(FileActionRepository::class.java.classLoader, arrayOf(FileActionRepository::class.java)) { _, method, _ ->
        throw AssertionError("이동 입력이 파일 작업을 불렀다: ${method.name}")
    } as FileActionRepository

internal class GatedLocalNavigator : FileNavigatorRepository, StoragePathRules {
    override val currentPath = MutableStateFlow<String?>("/s/dir")
    override val listingRequest = MutableStateFlow<ListingRequest?>(null)
    override val directoryListing = MutableStateFlow<DirectoryListing>(DirectoryListing.NoPath)
    val gate = CompletableDeferred<Unit>()
    val requested = mutableListOf<String>()

    override suspend fun navigate(path: String): NavigateResult {
        requested += path
        gate.await()
        currentPath.value = path
        return NavigateResult.Navigated
    }

    override fun refresh() {}
    override fun getParentPath(path: String): String? = path.substringBeforeLast('/', "").ifEmpty { null }
    override fun displayNameOf(path: String): String = path.substringAfterLast('/')
}
