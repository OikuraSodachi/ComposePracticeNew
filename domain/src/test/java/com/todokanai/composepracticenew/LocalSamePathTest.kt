package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.RelocateOperation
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
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalSamePathTest {

    private val scope = CoroutineScope(Job())

    private val notices = RecordingOperationNotices()

    private val paths = TablePathRules(
        mapOf("deep" to "inner", "inner" to "src", "src" to "root", "otherInner" to "other", "other" to "root")
    )
    private val local = LocalFileOperationUseCase(
        FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope),
        notices, NoOpFileActionRepository, FileNameUseCase(NoStorageNameRules), paths
    )

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `목적지가 원본의 부모면 복사를 거부한다`() {
        local.copy(setOf("src"), "root") {}

        assertEquals(listOf(NoticeMessage.SameDestination(RelocateOperation.COPY)), notices.failures)
    }

    @Test
    fun `목적지가 원본 자신이면 복사를 거부한다`() {
        local.copy(setOf("src"), "src") {}

        assertEquals(listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.COPY, "src")), notices.failures)
    }

    @Test
    fun `목적지가 원본 자신이면 이동을 거부한다`() {
        local.move(setOf("src"), "src") {}

        assertEquals(listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.MOVE, "src")), notices.failures)
    }

    @Test
    fun `목적지가 원본 안쪽이면 이동을 거부한다`() {
        local.move(setOf("src"), "inner") {}

        assertEquals(listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.MOVE, "src")), notices.failures)
    }

    @Test
    fun `목적지가 원본보다 여러 단계 안쪽이어도 이동을 거부한다`() {
        local.move(setOf("src"), "deep") {}

        assertEquals(listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.MOVE, "src")), notices.failures)
    }

    @Test
    fun `여러 원본 중 하나라도 목적지를 안에 품으면 그 원본 이름으로 거부한다`() {
        local.copy(setOf("other", "src"), "inner") {}

        assertEquals(listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.COPY, "src")), notices.failures)
    }

    @Test
    fun `원본 안쪽이면서 다른 원본이 이미 있는 폴더면 원본 안쪽이라는 것만 알린다`() {
        local.copy(setOf("inner", "src"), "src") {}

        assertEquals(listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.COPY, "src")), notices.failures)
    }

    @Test
    fun `목적지가 원본과 관계없는 곳이면 거부하지 않는다`() {
        local.copy(setOf("src"), "other") {}

        assertEquals(emptyList<NoticeMessage>(), notices.failures)
    }

    @Test
    fun `목적지가 원본의 형제 안쪽이면 거부하지 않는다`() {
        local.move(setOf("src"), "otherInner") {}

        assertEquals(emptyList<NoticeMessage>(), notices.failures)
    }

    private class TablePathRules(private val parents: Map<String, String>) : StoragePathRules {
        override fun getParentPath(path: String): String? = parents[path]
        override fun displayNameOf(path: String): String = path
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
