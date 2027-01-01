package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FileHolderItem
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
import org.junit.Assert.assertNull
import org.junit.Test

class LocalUnzipTargetTest {

    private val scope = CoroutineScope(Job())

    private val notices = RecordingOperationNotices()
    private val local = LocalFileOperationUseCase(FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope), notices, ZipOnlyRepository, FileNameUseCase(NoStorageNameRules), LocalPathRules())

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `저장소가 지원하는 형식의 파일은 풀 수 있다`() {
        assertEquals(UnzipTarget("/d/a.zip"), local.unzipTargetOf(listOf(item("/d/a.zip", isDirectory = false))))
    }

    @Test
    fun `저장소가 지원하지 않는 형식은 풀 수 없다`() {
        assertNull(local.unzipTargetOf(listOf(item("/d/a.txt", isDirectory = false))))
    }

    @Test
    fun `이름이 아카이브 형식이어도 폴더는 풀 수 없다`() {
        assertNull(local.unzipTargetOf(listOf(item("/d/a.zip", isDirectory = true))))
    }

    @Test
    fun `저장소가 압축 파일 하나로 묶는 여러 항목은 풀 수 있다`() {
        assertEquals(UnzipTarget("/d/a.zip"), local.unzipTargetOf(listOf(item("/d/a.zip", isDirectory = false), item("/d/a.z01", isDirectory = false))))
    }

    @Test
    fun `저장소가 압축 파일 여럿으로 묶는 항목은 풀 수 없다`() {
        assertNull(local.unzipTargetOf(listOf(item("/d/a.zip", isDirectory = false), item("/d/b.zip", isDirectory = false))))
    }

    @Test
    fun `선택이 비어 있으면 풀 수 없다`() {
        assertNull(local.unzipTargetOf(emptyList()))
    }

    @Test
    fun `묶이지 않는 선택을 풀려고 하면 압축 해제 실패를 알린다`() {
        assertNull(local.unzipTargetOrReject(listOf(item("/d/a.zip", isDirectory = false), item("/d/b.zip", isDirectory = false))))

        assertEquals(listOf(NoticeMessage.OperationFailed(OperationKind.Tracked(FileOperationType.UNZIP), IoResult.ItemFailed(FailureReason.Unexpected))), notices.failures)
    }

    @Test
    fun `묶이는 선택은 알림 없이 풀 대상을 돌려준다`() {
        assertEquals(UnzipTarget("/d/a.zip"), local.unzipTargetOrReject(listOf(item("/d/a.zip", isDirectory = false))))

        assertEquals(emptyList<NoticeMessage>(), notices.failures)
    }

    private fun item(path: String, isDirectory: Boolean) =
        FileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), sizeBytes = null, lastModifiedMillis = 0L)

    private object ZipOnlyRepository : FileActionRepository {
        override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = IoResult.Done
        override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener) = IoResult.Done
        override fun supportedArchiveFormats() = ArchiveFormat.entries.toSet()
        override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken) = IoResult.Done
        override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) = IoResult.Done
        override fun extractionTargetOf(paths: Set<String>): String? =
            paths.filterNot { it.endsWith(".z01") }.takeIf { targets -> targets.all { it.endsWith(".zip") } }?.singleOrNull()
        override suspend fun makeDirectory(parentPath: String, name: EntryName) = IoResult.Done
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
