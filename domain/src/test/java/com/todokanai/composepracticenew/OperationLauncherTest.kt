package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.InstantOperation
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.operation.UnexpectedFailureRecorder
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationLauncherTest {

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val progressReporter = RecordingProgressReporter()

    private val notices = RecordingOperationNotices()
    private val notifier = RecordingNotifier()
    private val recordedFailures = mutableListOf<Throwable>()
    private val orchestrator = FileOperationOrchestrator(notifier, progressReporter, notices, GrantedProtection, UnexpectedQuestions, UnexpectedFailureRecorder { recordedFailures += it }, scope)

    private val propagated = mutableListOf<Throwable>()
    private val propagatingScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> propagated += e })
    private val propagatingOrchestrator = FileOperationOrchestrator(notifier, progressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, propagatingScope)

    private val instant = OperationKind.Instant(InstantOperation.MAKE_FOLDER, "new")

    @After
    fun tearDown() {
        scope.cancel()
        propagatingScope.cancel()
    }

    @Test
    fun `성공하면 완료를 알리고 진행 상태를 지운다`() {
        launch { IoResult.Done }

        assertEquals(listOf(NoticeMessage.Completed(instant)), notices.completions)
        assertTrue(notices.failures.isEmpty())
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `실패 결과는 그 메시지로 실패를 알리고 진행 상태를 지운다`() {
        launch { IoResult.ConnectionLost(FailureReason.IoFailed("끊김")) }

        assertEquals(listOf(NoticeMessage.OperationFailed(instant, IoResult.ConnectionLost(FailureReason.IoFailed("끊김")))), notices.failures)
        assertTrue(notices.completions.isEmpty())
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `메시지가 없는 실패는 메시지 없는 실패로 알린다`() {
        launch { IoResult.ItemFailed(null) }

        assertEquals(listOf(NoticeMessage.OperationFailed(instant, IoResult.ItemFailed(null))), notices.failures)
    }

    @Test
    fun `구현 오류는 기록하고 그 작업만 일반 실패로 끝내며 다음 작업은 계속 실행한다`() {
        launch { throw IllegalStateException("구현 오류") }
        launch { IoResult.Done }

        assertEquals(listOf("구현 오류"), recordedFailures.map { it.message })
        assertEquals(listOf(NoticeMessage.OperationFailed(instant, IoResult.ItemFailed(FailureReason.Unexpected))), notices.failures)
        assertEquals(listOf(NoticeMessage.Completed(instant)), notices.completions)
    }

    @Test
    fun `완료를 알린 뒤 보고 중 예외는 실패로 또 알리지 않고 스코프에 전파한다`() {
        launchFailingRefresh { IoResult.Done }

        assertEquals(listOf(NoticeMessage.Completed(instant)), notices.completions)
        assertTrue(notices.failures.isEmpty())
        assertEquals(listOf("completed 1"), notifier.calls)
        assertEquals(listOf("갱신 오류"), propagated.map { it.message })
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `실패를 알린 뒤 보고 중 예외는 실패로 또 알리지 않고 스코프에 전파한다`() {
        launchFailingRefresh { IoResult.ItemFailed(FailureReason.IoFailed("실패")) }

        assertEquals(listOf(NoticeMessage.OperationFailed(instant, IoResult.ItemFailed(FailureReason.IoFailed("실패")))), notices.failures)
        assertTrue(notices.completions.isEmpty())
        assertEquals(listOf("cancel 1"), notifier.calls)
        assertEquals(listOf("갱신 오류"), propagated.map { it.message })
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `취소를 알린 뒤 보고 중 예외는 실패로 알리지 않고 스코프에 전파한다`() {
        val gate = CompletableDeferred<Unit>()
        launchFailingRefresh(FileOperationType.COPY) { gate.await(); IoResult.Done }

        propagatingOrchestrator.cancel(1)

        assertEquals(listOf(NoticeMessage.Cancelled(OperationKind.Tracked(FileOperationType.COPY))), notices.completions)
        assertTrue(notices.failures.isEmpty())
        assertEquals(listOf("cancel 1"), notifier.calls)
        assertEquals(listOf("갱신 오류"), propagated.map { it.message })
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `진행 알림과 완료 알림은 그 작업에 발급한 ID를 가리킨다`() {
        launch(FileOperationType.COPY) { onProgress -> onProgress(ProgressPhase.Counted(1, passedOver = 0, 2, "a")); IoResult.Done }
        launch(FileOperationType.MOVE) { onProgress -> onProgress(ProgressPhase.Counted(1, passedOver = 0, 2, "a")); IoResult.Done }

        assertEquals(listOf("progress 1", "completed 1", "progress 2", "completed 2"), notifier.calls)
    }

    @Test
    fun `진행 알림이 없는 순간 작업도 완료하면 완료 알림을 띄운다`() {
        launch { IoResult.Done }

        assertEquals(listOf("completed 1"), notifier.calls)
    }

    @Test
    fun `실패하면 그 작업에 발급한 ID의 알림을 지운다`() {
        launch { IoResult.Done }
        launch(FileOperationType.COPY) { onProgress -> onProgress(ProgressPhase.Counted(1, passedOver = 0, 2, "a")); IoResult.ItemFailed(FailureReason.IoFailed("실패")) }

        assertEquals(listOf("completed 1", "progress 2", "cancel 2"), notifier.calls)
    }

    @Test
    fun `일시 중단한 작업을 취소하면 완료·실패 대신 취소를 알리고 진행 알림과 진행 상태를 지운다`() {
        val gate = CompletableDeferred<Unit>()
        launch(FileOperationType.COPY) { gate.await(); IoResult.Done }

        orchestrator.cancel(1)

        assertEquals(listOf(NoticeMessage.Cancelled(OperationKind.Tracked(FileOperationType.COPY))), notices.completions)
        assertTrue(notices.failures.isEmpty())
        assertEquals(listOf("cancel 1"), notifier.calls)
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `일시 중단한 순간 작업을 취소하면 그 작업으로 취소를 알린다`() {
        val gate = CompletableDeferred<Unit>()
        launch { gate.await(); IoResult.Done }

        orchestrator.cancel(1)

        assertEquals(listOf(NoticeMessage.Cancelled(instant)), notices.completions)
        assertTrue(notices.failures.isEmpty())
    }

    @Test
    fun `진행 상태가 나타나자마자 취소하면 작업을 실행하지 않고 취소를 한 번 알리며 진행 상태를 지운다`() {
        var ran = false
        progressReporter.onSet = { orchestrator.cancel(it) }

        launch(FileOperationType.COPY) { ran = true; IoResult.Done }

        assertFalse(ran)
        assertEquals(listOf(NoticeMessage.Cancelled(OperationKind.Tracked(FileOperationType.COPY))), notices.completions)
        assertTrue(notices.failures.isEmpty())
        assertEquals(listOf(1), progressReporter.removed)
    }

    @Test
    fun `취소된 뒤의 진행 보고는 취소를 던져 작업을 멈춘다`() {
        var reachedAfterProgress = false
        launch(FileOperationType.UPLOAD) { onProgress ->
            orchestrator.cancel(1)
            onProgress(ProgressPhase.Counted(1, passedOver = 0, 10, "a"))
            reachedAfterProgress = true
            IoResult.Done
        }

        assertFalse(reachedAfterProgress)
        assertEquals(listOf(NoticeMessage.Cancelled(OperationKind.Tracked(FileOperationType.UPLOAD))), notices.completions)
        assertEquals(listOf("cancel 1"), notifier.calls)
    }

    @Test
    fun `항목을 마친 뒤의 보고는 취소된 뒤에도 던지지 않아 끝난 작업의 실패를 알린다`() {
        val failure = IoResult.ItemFailed(FailureReason.IoFailed("x"))
        launch(FileOperationType.DELETE) { onProgress ->
            orchestrator.cancel(1)
            onProgress.afterItem(ProgressPhase.Counted(10, passedOver = 0, 10, "a"))
            failure
        }

        assertEquals(listOf(NoticeMessage.OperationFailed(OperationKind.Tracked(FileOperationType.DELETE), failure)), notices.failures)
        assertEquals(emptyList<NoticeMessage>(), notices.completions)
    }

    @Test
    fun `작업이 끝난 뒤에 온 취소 요청은 결과 알림과 목록 갱신을 바꾸지 않는다`() {
        val refreshGate = CompletableDeferred<Unit>()
        var refreshed = false
        orchestrator.launch(operationType = FileOperationType.COPY, onRefresh = { refreshGate.await(); refreshed = true }) { IoResult.Done }

        orchestrator.cancel(1)
        refreshGate.complete(Unit)

        assertEquals(listOf(NoticeMessage.Completed(OperationKind.Tracked(FileOperationType.COPY))), notices.completions)
        assertTrue(refreshed)
        assertEquals(listOf("completed 1"), notifier.calls)
    }

    @Test
    fun `끝난 작업이나 없는 작업의 취소 요청은 무시한다`() {
        launch { IoResult.Done }

        orchestrator.cancel(1)
        orchestrator.cancel(99)

        assertEquals(listOf(NoticeMessage.Completed(instant)), notices.completions)
    }

    private fun launch(block: suspend () -> IoResult<Unit>) = orchestrator.launchInstant(instant, onRefresh = {}, block = block)

    private fun launch(
        operationType: FileOperationType,
        block: suspend (onProgress: ProgressListener) -> IoResult<Unit>
    ) = orchestrator.launch(operationType = operationType, onRefresh = {}, block = block)

    private fun launchFailingRefresh(block: suspend () -> IoResult<Unit>) =
        propagatingOrchestrator.launchInstant(instant, onRefresh = { throw IllegalStateException("갱신 오류") }, block = block)

    private fun launchFailingRefresh(operationType: FileOperationType, block: suspend () -> IoResult<Unit>) =
        propagatingOrchestrator.launch(
            operationType = operationType,
            onRefresh = { throw IllegalStateException("갱신 오류") }
        ) { block() }

    private class RecordingProgressReporter : ProgressReporter {
        val removed = mutableListOf<Int>()
        var onSet: (instanceId: Int) -> Unit = {}
        override fun setProgressState(instanceId: Int, state: ProgressState) = onSet(instanceId)
        override fun removeProgress(instanceId: Int) { removed += instanceId }
    }

    private class RecordingNotifier : FileOperationNotifier {
        val calls = mutableListOf<String>()
        override fun progressNotification(state: ProgressState, instanceId: Int) { calls += "progress $instanceId" }
        override fun completedNotification(kind: OperationKind, instanceId: Int) { calls += "completed $instanceId" }
        override fun cancelNotification(instanceId: Int) { calls += "cancel $instanceId" }
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
    }
}
