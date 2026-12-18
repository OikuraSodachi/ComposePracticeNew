package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.operation.OperationProtection
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationProtectionGateTest {

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val progressReporter = MapProgressReporter()
    private val notices = RecordingOperationNotices()
    private val protection = GatedProtection()
    private val orchestrator = FileOperationOrchestrator(NoOpNotifier, progressReporter, notices, protection, UnexpectedQuestions, NoOpFailureRecorder, scope)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `보호를 받기 전에는 작업을 실행하지 않고 받은 뒤에 실행한다`() {
        var ran = false
        orchestrator.launch(FileOperationType.COPY, onRefresh = {}) { _ ->
            ran = true
            IoResult.Done
        }
        assertFalse(ran)
        assertEquals(1, progressReporter.progressMap.value.size)

        protection.result.complete(IoResult.Done)

        assertTrue(ran)
        assertEquals(listOf(NoticeMessage.Completed(OperationKind.Tracked(FileOperationType.COPY))), notices.completions)
    }

    @Test
    fun `보호가 거부되면 작업을 실행하지 않고 실패로 끝낸다`() {
        var ran = false
        orchestrator.launch(FileOperationType.COPY, onRefresh = {}) { _ ->
            ran = true
            IoResult.Done
        }

        protection.result.complete(IoResult.ItemFailed(FailureReason.IoFailed("보호 거부")))

        assertFalse(ran)
        assertEquals(listOf(NoticeMessage.OperationFailed(OperationKind.Tracked(FileOperationType.COPY), IoResult.ItemFailed(FailureReason.IoFailed("보호 거부")))), notices.failures)
        assertTrue(notices.completions.isEmpty())
        assertTrue(progressReporter.progressMap.value.isEmpty())
    }

    @Test
    fun `순간 작업은 보호를 요청하지 않고 바로 실행한다`() {
        var ran = false
        orchestrator.launchInstant(OperationKind.Instant(InstantOperation.MAKE_FOLDER, "new"), onRefresh = {}) {
            ran = true
            IoResult.Done
        }

        assertTrue(ran)
        assertEquals(0, protection.requests)
    }

    private class GatedProtection : OperationProtection {
        val result = CompletableDeferred<IoResult<Unit>>()
        var requests = 0
        override suspend fun acquire(): IoResult<Unit> {
            requests++
            return result.await()
        }
    }

    private class MapProgressReporter : ProgressReporter {
        val progressMap = MutableStateFlow<Map<Int, ProgressState>>(emptyMap())
        override fun setProgressState(instanceId: Int, state: ProgressState) {
            progressMap.value = progressMap.value + (instanceId to state)
        }
        override fun removeProgress(instanceId: Int) {
            progressMap.value = progressMap.value - instanceId
        }
    }

    private object NoOpNotifier : FileOperationNotifier {
        override fun progressNotification(state: ProgressState, instanceId: Int) {}
        override fun completedNotification(kind: OperationKind, instanceId: Int) {}
        override fun cancelNotification(instanceId: Int) {}
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
    }
}
