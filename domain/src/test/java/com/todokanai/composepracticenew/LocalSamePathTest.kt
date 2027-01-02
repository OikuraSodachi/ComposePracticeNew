package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.RelocateOperation
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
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
        notices, RelocatingRepository, FileNameUseCase(NoStorageNameRules), paths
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

    private object RelocatingRepository : FileActionRepository by UnexpectedFileActions {
        override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
        override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = IoResult.Done
    }
}
