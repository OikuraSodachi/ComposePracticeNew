package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.UnzipTarget
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalDeleteBatchTest {

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

    private val fileActionRepo = RecordingDeleteRepository()

    private val local = LocalFileOperationUseCase(
        FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, RecordingOperationNotices(), GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope),
        RecordingOperationNotices(),
        fileActionRepo,
        FileNameUseCase(NoStorageNameRules),
        LocalPathRules()
    )

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `여러 대상을 지우면 저장소를 한 번만 부르고 모든 대상을 함께 넘긴다`() {
        local.delete(linkedSetOf("/d/a", "/d/b.txt", "/d/c")) {}

        assertEquals(listOf(setOf("/d/a", "/d/b.txt", "/d/c")), fileActionRepo.deleteCalls)
    }

    private object NoOpProgressReporter : ProgressReporter {
        override fun setProgressState(instanceId: Int, state: ProgressState) {}
        override fun removeProgress(instanceId: Int) {}
    }

    private class RecordingDeleteRepository : FileActionRepository {
        val deleteCalls = mutableListOf<Set<String>>()
        override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = IoResult.Done.also { deleteCalls += targetFiles }
        override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener) = IoResult.Done
        override fun supportedArchiveFormats() = ArchiveFormat.entries.toSet()
        override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken) = IoResult.Done
        override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) = IoResult.Done
        override fun extractionTargetOf(paths: Set<String>): String? = null
        override suspend fun makeDirectory(parentPath: String, name: EntryName) = IoResult.Done
    }

    private object NoOpNotifier : FileOperationNotifier {
        override fun progressNotification(state: ProgressState, instanceId: Int) {}
        override fun completedNotification(kind: OperationKind, instanceId: Int) {}
        override fun cancelNotification(instanceId: Int) {}
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
    }
}
