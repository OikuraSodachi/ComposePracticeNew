package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.TimeSource

class FileOperationOrchestrator(
    private val notifier: FileOperationNotifier,
    private val progressReporter: ProgressReporter,
    private val notices: OperationNoticeReporter,
    private val protection: OperationProtection,
    private val questions: OperationQuestionAsker,
    private val failureRecorder: UnexpectedFailureRecorder,
    private val appScope: CoroutineScope,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic
) {
    private val startLock = Any()

    private var lastInstanceId = 0

    private val runningJobs = ConcurrentHashMap<Int, Job>()

    fun cancel(instanceId: Int) {
        runningJobs[instanceId]?.cancel()
    }

    private fun <T> register(job: Job, onRegistered: (instanceId: Int) -> T): Registration<T> = synchronized(startLock) {
        val instanceId = ++lastInstanceId
        runningJobs[instanceId] = job
        Registration(instanceId, onRegistered(instanceId))
    }

    private fun unregister(instanceId: Int) {
        progressReporter.removeProgress(instanceId)
        runningJobs.remove(instanceId)
    }

    private fun startProgress(instanceId: Int, operationType: FileOperationType): OperationProgress =
        OperationProgress(instanceId, operationType, progressReporter, notifier, RemainingTimeEstimator(timeSource)).also { it.start() }

    internal fun launch(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        block: suspend (onProgress: ProgressListener) -> IoResult<Unit>
    ) = launchTracked(operationType, onRefresh) { progress -> OperationOutcome.Finished(block(progressListenerOf(progress))) }

    internal fun launchInstant(kind: OperationKind.Instant, onRefresh: suspend () -> Unit, block: suspend () -> IoResult<Unit>) {
        launchOperation(OperationCallback(kind, onRefresh), onRegistered = {}) { OperationOutcome.Finished(block()) }
    }

    internal fun launchAsking(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        block: suspend (onProgress: ProgressListener, prompts: OperationPrompts) -> IoResult<Unit>
    ) = launchTracked(operationType, onRefresh) { progress ->
        val prompter = OperationPrompter(
            operationType = operationType,
            questions = questions,
            onAwaiting = progress::onAwaitingAnswer,
            onAnswered = progress::onAnswered,
        )
        try {
            OperationOutcome.Finished(block(progressListenerOf(progress), prompter))
        } catch (e: UnansweredQuestion) {
            OperationOutcome.Unanswered(operationType, e.kind, e.name)
        }
    }

    private fun launchTracked(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        work: suspend (OperationProgress) -> OperationOutcome
    ) {
        val callback = OperationCallback(OperationKind.Tracked(operationType), onRefresh)
        launchOperation(callback, onRegistered = { startProgress(it, operationType) }) { progress ->
            protection.acquire().valueOr { return@launchOperation OperationOutcome.Finished(it) }
            clearingStalledEstimate(progress) { work(progress) }
        }
    }

    private suspend fun clearingStalledEstimate(progress: OperationProgress, work: suspend () -> OperationOutcome): OperationOutcome =
        keepingFinished { finish ->
            coroutineScope {
                val watch = launch { progress.clearEstimateWheneverStalled() }
                try {
                    finish(work())
                } finally {
                    watch.cancel()
                }
            }
        }

    private suspend fun progressListenerOf(progress: OperationProgress): ProgressListener {
        val job = currentCoroutineContext().job
        return object : ProgressListener {
            override fun invoke(phase: ProgressPhase) {
                job.ensureActive()
                progress.report(phase)
            }

            override fun afterItem(phase: ProgressPhase) = progress.report(phase)
        }
    }

    private fun <T> launchOperation(
        callback: OperationCallback,
        onRegistered: (instanceId: Int) -> T,
        work: suspend (T) -> OperationOutcome
    ) {
        appScope.launch {
            val (instanceId, registered) = register(coroutineContext.job, onRegistered)
            try {
                val outcome = runWork(instanceId, callback) {
                    ensureActive()
                    work(registered)
                }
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
                unregister(instanceId)
            }
        }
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

    private data class Registration<T>(val instanceId: Int, val registered: T)

    private sealed interface OperationOutcome {
        data class Finished(val result: IoResult<Unit>) : OperationOutcome

        data class Unanswered(val operationType: FileOperationType, val kind: QuestionKind, val name: String) : OperationOutcome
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
