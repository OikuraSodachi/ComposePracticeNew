package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.QuestionRequest
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.ConflictAnswer
import com.todokanai.composepracticenew.model.PasswordAnswer
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FileLaunchResult
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationNoticeKind
import com.todokanai.composepracticenew.model.UnzipTarget
import com.todokanai.composepracticenew.model.kind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteConnectionState
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.operation.OperationProtection
import com.todokanai.composepracticenew.operation.UnexpectedFailureRecorder
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.FileLauncher
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.RemoteConnectionController
import com.todokanai.composepracticenew.repository.RemoteConnectionRepository
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.SortPreferenceRepository
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.usecase.CancelOperationUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeNavigator : FileNavigatorRepository, StoragePathRules {
    override val currentPath = MutableStateFlow<String?>(null)
    override val listingRequest = MutableStateFlow<ListingRequest?>(null)
    override val directoryListing = MutableStateFlow<DirectoryListing>(DirectoryListing.NoPath)
    private var generation = 0L

    fun moveTo(path: String): ListingRequest {
        currentPath.value = path
        return ListingRequest(path, ++generation).also { listingRequest.value = it }
    }

    override suspend fun navigate(path: String) = NavigateResult.Navigated
    var refreshCount = 0
        private set

    override fun refresh() { refreshCount++ }
    override fun getParentPath(path: String): String? = null
    override fun displayNameOf(path: String): String = path.substringAfterLast('/').ifEmpty { path }
}

internal class RecordingProgressReporter : ProgressReporter {
    override fun setProgressState(instanceId: Int, state: ProgressState) {}
    override fun removeProgress(instanceId: Int) {}
}

internal class RecordingTransferRepository : RemoteFileTransferRepository {
    val calls = mutableListOf<String>()
    override suspend fun download(session: RemoteSession, items: List<com.todokanai.composepracticenew.model.FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit> {
        items.forEach { calls += "download ${it.path}" }
        return IoResult.Done
    }
    override suspend fun upload(session: RemoteSession, items: List<com.todokanai.composepracticenew.model.FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener): IoResult<Unit> {
        items.forEach { calls += "upload ${it.path}" }
        return IoResult.Done
    }
}

internal object NoOpMutationRepository : RemoteFileMutationRepository {
    override suspend fun rename(session: RemoteSession, path: String, newName: EntryName) = IoResult.Done
    override suspend fun delete(session: RemoteSession, items: List<com.todokanai.composepracticenew.model.FileHolderItem>, onProgress: ProgressListener) = IoResult.Done
    override suspend fun makeDirectory(session: RemoteSession, parentPath: String, name: EntryName) = IoResult.Done
}

internal class RecordingFileActionRepository : FileActionRepository {
    val calls = mutableListOf<String>()

    val unzipLayouts = mutableListOf<ExtractLayout>()

    override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: String?, onProgress: ProgressListener) = IoResult.Done.also { calls += "compress" }
    override fun supportedArchiveFormats() = ArchiveFormat.entries.toSet()
    override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done.also { calls += "copy" }
    override suspend fun renameFile(targetFile: String, newName: EntryName, overwrite: Boolean) = IoResult.Done.also { calls += "rename" }
    override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = IoResult.Done.also { calls += "delete" }
    override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done.also { calls += "move" }
    override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) =
        IoResult.Done.also { calls += "unzip"; unzipLayouts += layout }
    override fun extractionTargetOf(paths: Set<String>): String? = null
    override suspend fun makeDirectory(parentPath: String, name: EntryName) = IoResult.Done.also { calls += "mkdir" }
}

internal class InMemorySortPreference : SortPreferenceRepository {
    override val sortBy = MutableStateFlow(SortMode.BY_DEFAULT)
    override fun saveSortBy(value: SortMode) { sortBy.value = value }
}

internal object NoOpNotifier : FileOperationNotifier {
    override fun progressNotification(state: ProgressState, instanceId: Int) {}
    override fun completedNotification(kind: OperationKind, instanceId: Int) {}
    override fun cancelNotification(instanceId: Int) {}
    override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
}

internal object GrantedProtection : OperationProtection {
    override suspend fun acquire(): IoResult<Unit> = IoResult.Done
}

internal object FixedMessages : NewFolderNameDefaults {
    override val defaultNewFolderName = "새 폴더"
}

internal class FakeConnectionRepository : RemoteConnectionRepository, RemoteConnectionController {
    override val isConnecting = MutableStateFlow(false)
    override val connectionState = MutableStateFlow<RemoteConnectionState>(RemoteConnectionState.Connected("server"))
    override suspend fun connect(item: RemoteStorageItem): ConnectResult {
        connectionState.value = RemoteConnectionState.Connected(item.name)
        return ConnectResult.Connected
    }
    override suspend fun disconnect() { connectionState.value = RemoteConnectionState.Disconnected }
    override suspend fun drop(): Boolean {
        if (connectionState.value !is RemoteConnectionState.Connected) return false
        connectionState.value = RemoteConnectionState.Lost
        return true
    }
}

internal fun idleCancelOperationUseCase() =
    CancelOperationUseCase(FileOperationOrchestrator(NoOpNotifier, RecordingProgressReporter(), RecordingOperationNotices(), GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, CoroutineScope(Job())))

internal class RecordingFileLauncher : FileLauncher {
    val launched = mutableListOf<String>()

    override fun launch(path: String): FileLaunchResult {
        launched += path
        return FileLaunchResult.Launched
    }
}

internal class RecordingOperationNotices : OperationNoticeReporter {
    val failures = mutableListOf<NoticeMessage>()

    val completions = mutableListOf<NoticeMessage>()

    override fun report(message: NoticeMessage) {
        when (message.kind) {
            OperationNoticeKind.FAILURE -> failures += message
            OperationNoticeKind.COMPLETION -> completions += message
        }
    }
}

internal object UnexpectedQuestions : OperationQuestionAsker {
    override suspend fun <A : Any> ask(operationType: FileOperationType, request: QuestionRequest<A>): A = when (request) {
        is QuestionRequest.Conflict -> throw AssertionError("예상하지 못한 충돌 질문: ${request.conflict}")
        is QuestionRequest.ArchivePassword -> throw AssertionError("예상하지 못한 비밀번호 질문: ${request.archiveName}")
    }
}

internal object NoOpFailureRecorder : UnexpectedFailureRecorder {
    override fun record(error: Throwable) {}
}
