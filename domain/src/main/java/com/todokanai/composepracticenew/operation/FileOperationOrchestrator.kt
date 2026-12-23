package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class FileOperationOrchestrator(
    private val notifier: FileOperationNotifier,
    private val progressReporter: ProgressReporter,
    private val notices: OperationNoticeReporter,
    private val protection: OperationProtection,
    private val questions: OperationQuestionAsker,
    private val failureRecorder: UnexpectedFailureRecorder,
    private val appScope: CoroutineScope
) {
    private val startLock = Any()

    private var lastInstanceId = 0

    private val runningJobs = ConcurrentHashMap<Int, Job>()

    fun cancel(instanceId: Int) {
        runningJobs[instanceId]?.cancel()
    }

    private fun startHandle(kind: OperationKind): ProgressHandle = synchronized(startLock) {
        val handle = ProgressHandle(++lastInstanceId, progressReporter)
        when (kind) {
            is OperationKind.Tracked -> handle.set(ProgressState(kind.type, ProgressPhase.Starting))
            is OperationKind.Instant -> Unit
        }
        handle
    }

    internal fun launch(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        block: suspend (onProgress: ProgressListener) -> IoResult<Unit>
    ) {
        val kind = OperationKind.Tracked(operationType)
        val handle = startHandle(kind)
        val callback = OperationCallback(kind, onRefresh)
        launchOperation(handle, callback) {
            protection.acquire().valueOr { return@launchOperation OperationOutcome.Finished(it) }
            OperationOutcome.Finished(block(progressListenerOf(handle, operationType)))
        }
    }

    internal fun launchInstant(kind: OperationKind.Instant, onRefresh: suspend () -> Unit, block: suspend () -> IoResult<Unit>) {
        val handle = startHandle(kind)
        val callback = OperationCallback(kind, onRefresh)
        launchOperation(handle, callback) { OperationOutcome.Finished(block()) }
    }

    internal fun launchAsking(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        block: suspend (onProgress: ProgressListener, prompts: OperationPrompts) -> IoResult<Unit>
    ) {
        val kind = OperationKind.Tracked(operationType)
        val handle = startHandle(kind)
        val callback = OperationCallback(kind, onRefresh)
        launchOperation(handle, callback) {
            protection.acquire().valueOr { return@launchOperation OperationOutcome.Finished(it) }
            val prompter = OperationPrompter(
                operationType = operationType,
                questions = questions,
                onAwaiting = { kind -> notifier.awaitingAnswerNotification(operationType, kind, handle.instanceId) },
                onAnswered = { handle.latest?.let { notifier.progressNotification(it, handle.instanceId) } },
            )
            try {
                OperationOutcome.Finished(block(progressListenerOf(handle, operationType), prompter))
            } catch (e: UnansweredQuestion) {
                OperationOutcome.Unanswered(operationType, e.kind, e.name)
            }
        }
    }

    private suspend fun progressListenerOf(handle: ProgressHandle, operationType: FileOperationType): ProgressListener {
        val job = currentCoroutineContext().job
        return ProgressListener { phase ->
            job.ensureActive()
            val state = ProgressState(operationType, phase)
            handle.set(state)
            notifier.progressNotification(state, handle.instanceId)
        }
    }

    private fun launchOperation(
        progressHandle: ProgressHandle,
        callback: OperationCallback,
        work: suspend () -> OperationOutcome
    ) {
        val instanceId = progressHandle.instanceId
        val job = appScope.launch(start = CoroutineStart.LAZY) {
            try {
                val outcome = runWork(instanceId, callback, work)
                withContext(NonCancellable) {
                    when (outcome) {
                        is OperationOutcome.Finished -> when (val result = outcome.result) {
                            is IoResult.Success -> callback.onSuccess(instanceId)
                            is IoResult.Failure -> callback.onOperationFailed(result, instanceId)
                        }
                        is OperationOutcome.Unanswered -> callback.onFailure(
                            NoticeMessage.UnansweredQuestion(outcome.operationType, outcome.kind, outcome.name, MAX_QUESTION_ANSWER_WAIT.inWholeHours),
                            instanceId
                        )
                    }
                }
            } finally {
                progressHandle.clear()
            }
        }
        runningJobs[instanceId] = job
        job.invokeOnCompletion { runningJobs.remove(instanceId) }
        job.start()
    }

    private suspend fun runWork(instanceId: Int, callback: OperationCallback, work: suspend () -> OperationOutcome): OperationOutcome =
        try {
            work()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { callback.onCancelled(instanceId) }
            throw e
        } catch (e: Exception) {
            failureRecorder.record(e)
            OperationOutcome.Finished(IoResult.ItemFailed(FailureReason.Unexpected))
        }

    private sealed interface OperationOutcome {
        data class Finished(val result: IoResult<Unit>) : OperationOutcome

        data class Unanswered(val operationType: FileOperationType, val kind: QuestionKind, val name: String) : OperationOutcome
    }

    private class ProgressHandle(
        val instanceId: Int,
        private val progressReporter: ProgressReporter
    ) {
        @Volatile
        var latest: ProgressState? = null
            private set

        fun set(state: ProgressState) {
            latest = state
            progressReporter.setProgressState(instanceId, state)
        }

        fun clear() = progressReporter.removeProgress(instanceId)
    }

    private inner class OperationCallback(
        private val kind: OperationKind,
        private val onRefresh: suspend () -> Unit
    ) {
        suspend fun onSuccess(instanceId: Int) {
            notifier.completedNotification(kind, instanceId)
            notices.report(NoticeMessage.Completed(kind))
            onRefresh()
        }

        suspend fun onOperationFailed(failure: IoResult.Failure, instanceId: Int) =
            onFailure(NoticeMessage.OperationFailed(kind, failure), instanceId)

        suspend fun onFailure(message: NoticeMessage, instanceId: Int) {
            notifier.cancelNotification(instanceId)
            notices.report(message)
            onRefresh()
        }

        suspend fun onCancelled(instanceId: Int) {
            notifier.cancelNotification(instanceId)
            notices.report(NoticeMessage.Cancelled(kind))
            onRefresh()
        }
    }
}
