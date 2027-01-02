package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.UnzipTarget
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCompressFormatSupportTest {

    private val scope = CoroutineScope(Job())

    private val notices = RecordingOperationNotices()
    private val progressReporter = RecordingProgressReporter()

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `저장소가 지원하지 않는 형식은 저장소를 호출하지 않고 진행 표시 없이 거부한다`() {
        val repo = SupportingRepository(supported = emptySet())

        useCaseWith(repo).compress(setOf("/dir/a.txt"), "/dir", "archive", ArchiveFormat.ZIP, password = null) {}

        assertEquals(1, notices.failures.size)
        assertEquals(NoticeMessage.UnsupportedArchiveFormat(ArchiveFormat.ZIP.extension), notices.failures[0])
        assertTrue("저장소가 호출되면 안 됨: ${repo.calls}", repo.calls.isEmpty())
        assertTrue("진행이 시작되면 안 됨: ${progressReporter.started}", progressReporter.started.isEmpty())
    }

    @Test
    fun `저장소가 지원하는 형식은 거부하지 않는다`() {
        useCaseWith(SupportingRepository(supported = setOf(ArchiveFormat.ZIP))).compress(setOf("/dir/a.txt"), "/dir", "archive", ArchiveFormat.ZIP, password = null) {}

        assertTrue(notices.failures.toString(), notices.failures.isEmpty())
    }

    private fun useCaseWith(repo: FileActionRepository) =
        LocalFileOperationUseCase(FileOperationOrchestrator(NoOpNotifier, progressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope), notices, repo, FileNameUseCase(NoStorageNameRules), LocalPathRules())

    private class SupportingRepository(private val supported: Set<ArchiveFormat>) : FileActionRepository {
        val calls = mutableListOf<String>()
        override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener) = IoResult.Done.also { calls += "compress" }
        override fun supportedArchiveFormats() = supported
        override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken) = IoResult.Done
        override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = IoResult.Done
        override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) = IoResult.Done
        override fun extractionTargetOf(paths: Set<String>): String? = null
        override suspend fun makeDirectory(parentPath: String, name: EntryName) = IoResult.Done
    }

    private class RecordingProgressReporter : ProgressReporter {
        val started = mutableListOf<Int>()
        override fun setProgressState(instanceId: Int, state: ProgressState) { started += instanceId }
        override fun removeProgress(instanceId: Int) {}
    }

    private object NoOpNotifier : FileOperationNotifier {
        override fun progressNotification(state: ProgressState, instanceId: Int) {}
        override fun completedNotification(kind: OperationKind, instanceId: Int) {}
        override fun cancelNotification(instanceId: Int) {}
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
    }
}
