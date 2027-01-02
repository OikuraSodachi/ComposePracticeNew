package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.PasswordAnswer
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.QuestionRequest
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class OperationRemainingTimeTest {

    private val events = mutableListOf<String>()
    private var shown: Duration? = null

    @Test
    fun `진행 상태와 알림이 같은 추정을 받고, 멈추면 추정을 한 번 지운다`() = runTest {
        orchestrator().launch(FileOperationType.DELETE, onRefresh = {}) { onProgress ->
            reportFourSeconds(onProgress)
            awaitCancellation()
        }
        advanceTimeBy(4_001)
        assertEquals(6.seconds, shown)
        assertEquals("progress 6s", events.last())

        events.clear()
        advanceTimeBy(1.minutes.inWholeMilliseconds)

        assertNull(shown)
        assertEquals(listOf("progress null"), events)
    }

    @Test
    fun `답을 기다리는 동안 추정을 지우고 확인 필요 알림을 덮지 않으며, 답한 뒤 기다린 시간을 빼고 추정한다`() = runTest {
        orchestrator().launchAsking(FileOperationType.UNZIP, onRefresh = {}) { onProgress, prompts ->
            reportFourSeconds(onProgress)
            prompts.passwordFor("a.zip", ArchivePasswordPrompt.FIRST)
            reportFourSeconds(onProgress)
            awaitCancellation()
        }
        advanceTimeBy(4_001)
        assertEquals("awaiting", events.last())
        assertNull(shown)

        advanceTimeBy(ANSWER_DELAY.inWholeMilliseconds - 2)
        assertEquals("awaiting", events.last())

        advanceTimeBy(4_002)
        assertEquals(6.seconds, shown)
    }

    @Test
    fun `완료한 뒤에는 진행 알림을 띄우지 않는다`() = runTest {
        orchestrator().launch(FileOperationType.DELETE, onRefresh = {}) { onProgress ->
            reportFourSeconds(onProgress)
            IoResult.Done
        }

        advanceTimeBy(1.minutes.inWholeMilliseconds)
        runCurrent()

        assertEquals("completed", events.last())
    }

    @Test
    fun `일이 끝난 직후 취소해도 완료로 알린다`() = runTest {
        val orchestrator = orchestrator()
        orchestrator.launch(FileOperationType.DELETE, onRefresh = {}) { onProgress ->
            reportFourSeconds(onProgress)
            backgroundScope.launch { orchestrator.cancel(1) }
            IoResult.Done
        }

        advanceTimeBy(1.minutes.inWholeMilliseconds)
        runCurrent()

        assertEquals("completed", events.last())
    }

    private suspend fun reportFourSeconds(onProgress: ProgressListener) {
        onProgress(ProgressPhase.Counted(0, passedOver = 0, 10, "a"))
        repeat(4) {
            delay(1.seconds)
            onProgress(ProgressPhase.Counted(it + 1, passedOver = 0, 10, "a"))
        }
    }

    private fun TestScope.orchestrator() = FileOperationOrchestrator(
        RecordingNotifier(), RecordingReporter(), RecordingOperationNotices(), GrantedProtection, SlowAsker, NoOpFailureRecorder, backgroundScope, testTimeSource
    )

    private object SlowAsker : OperationQuestionAsker {
        @Suppress("UNCHECKED_CAST")
        override suspend fun <A : Any> ask(operationType: FileOperationType, request: QuestionRequest<A>): A {
            delay(ANSWER_DELAY)
            return PasswordAnswer.Enter(ArchivePassword("secret")) as A
        }
    }

    private inner class RecordingReporter : ProgressReporter {
        override fun setProgressState(instanceId: Int, state: ProgressState) { shown = state.remaining }
        override fun removeProgress(instanceId: Int) {}
    }

    private inner class RecordingNotifier : FileOperationNotifier {
        override fun progressNotification(state: ProgressState, instanceId: Int) { events += "progress ${state.remaining}" }
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) { events += "awaiting" }
        override fun completedNotification(kind: OperationKind, instanceId: Int) { events += "completed" }
        override fun cancelNotification(instanceId: Int) { events += "cancel" }
    }

    private companion object {
        val ANSWER_DELAY: Duration = 1.minutes
    }
}
