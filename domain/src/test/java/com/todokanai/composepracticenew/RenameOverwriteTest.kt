package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.model.UnzipTarget
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class RenameOverwriteTest {

    private val scope = CoroutineScope(Job())

    private val notices = RecordingOperationNotices()
    private val orchestrator = FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope)
    private val local = LocalFileOperationUseCase(orchestrator, notices, NoOpFileActionRepository, FileNameUseCase(NoStorageNameRules), LocalPathRules())
    private val remote = RemoteFileOperationUseCase(orchestrator, notices, NoOpTransferRepository, NoOpMutationRepository, ConnectedSessionProvider, FileNameUseCase(NoStorageNameRules))

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `로컬 파일은 기존 파일을 덮어쓴다`() {
        assertEquals(RenameOverwrite.REPLACE_FILE, local.renameOverwriteOf(isDirectory = false))
    }

    @Test
    fun `로컬 폴더는 두 폴더를 합친다`() {
        assertEquals(RenameOverwrite.MERGE_FOLDER, local.renameOverwriteOf(isDirectory = true))
    }

    @Test
    fun `원격은 파일과 폴더 모두 서버 동작에 따른다`() {
        assertEquals(RenameOverwrite.STORAGE_DEFINED, remote.renameOverwriteOf(isDirectory = false))
        assertEquals(RenameOverwrite.STORAGE_DEFINED, remote.renameOverwriteOf(isDirectory = true))
    }

    private object NoOpFileActionRepository : FileActionRepository {
        override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener) = IoResult.Done
        override fun supportedArchiveFormats() = ArchiveFormat.entries.toSet()
        override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken) = IoResult.Done
        override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = IoResult.Done
        override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) = IoResult.Done
        override fun extractionTargetOf(paths: Set<String>): String? = null
        override suspend fun makeDirectory(parentPath: String, name: EntryName) = IoResult.Done
    }

    private object NoOpMutationRepository : RemoteFileMutationRepository {
        override suspend fun rename(session: RemoteSession, path: String, newName: EntryName) = IoResult.Done
        override suspend fun delete(session: RemoteSession, items: List<FileHolderItem>, onProgress: ProgressListener) = IoResult.Done
        override suspend fun makeDirectory(session: RemoteSession, parentPath: String, name: EntryName) = IoResult.Done
    }

    private object NoOpTransferRepository : RemoteFileTransferRepository {
        override suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener) = IoResult.Done
    }

    private object NoOpProgressReporter : ProgressReporter {
        override fun setProgressState(instanceId: Int, state: ProgressState) {}
        override fun removeProgress(instanceId: Int) {}
    }

    private object NoOpNotifier : FileOperationNotifier {
        override fun progressNotification(state: ProgressState, instanceId: Int) {}
        override fun completedNotification(kind: OperationKind, instanceId: Int) {}
        override fun cancelNotification(instanceId: Int) {}
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
    }
}
