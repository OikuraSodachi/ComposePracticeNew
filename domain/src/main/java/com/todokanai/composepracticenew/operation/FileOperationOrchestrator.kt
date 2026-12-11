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

/**
 * 작업 인스턴스 ID는 이 클래스만 발급한다. 진행 핸들·완료 콜백·실행 엔진을 이 클래스 안에 private으로 두어, 작업은 이 클래스의 진입점([launch]·[launchInstant]·[launchAsking])으로만 띄우고, 발급하지 않은 ID로 작업을 띄울 수 없다(같은 모듈 안에서도).
 */
class FileOperationOrchestrator(
    private val notifier: FileOperationNotifier,
    private val progressReporter: ProgressReporter,
    private val notices: OperationNoticeReporter,
    private val protection: OperationProtection,
    private val questions: OperationQuestionAsker,
    private val failureRecorder: UnexpectedFailureRecorder,
    private val appScope: CoroutineScope
) {
    /** ID 발급과 진행 상태 등록을 한 단위로 묶는 잠금. 동시에 시작한 작업들이 progressMap에 ID 순서대로 나타나게 한다. */
    private val startLock = Any()

    /** [startLock] 안에서만 읽고 쓴다. */
    private var lastInstanceId = 0

    private val runningJobs = ConcurrentHashMap<Int, Job>()

    fun cancel(instanceId: Int) {
        runningJobs[instanceId]?.cancel()
    }

    /** 진행 상태를 발급과 동시에 등록하므로, progressMap에 나타나는 시점이 곧 작업 시작이다. */
    private fun startHandle(kind: OperationKind): ProgressHandle = synchronized(startLock) {
        val handle = ProgressHandle(++lastInstanceId, progressReporter)
        when (kind) {
            is OperationKind.Tracked -> handle.set(ProgressState(kind.type, ProgressPhase.Starting))
            is OperationKind.Instant -> Unit
        }
        handle
    }

    /** [block]은 onProgress가 던진 취소를 잡지 않고 전파해야 한다 — 일시 중단 없이 진행하는 작업은 진행 보고에서만 취소를 알 수 있어, 잡으면 취소한 뒤에도 작업이 이어진다. */
    fun launch(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        block: suspend (onProgress: (ProgressPhase) -> Unit) -> IoResult<Unit>
    ) {
        val kind = OperationKind.Tracked(operationType)
        val handle = startHandle(kind)
        val callback = OperationCallback(kind, onRefresh)
        launchOperation(handle, callback) {
            protection.acquire().valueOr { return@launchOperation OperationOutcome.Finished(it) }
            OperationOutcome.Finished(block(progressReporterOf(handle, operationType)))
        }
    }

    fun launchInstant(kind: OperationKind.Instant, onRefresh: suspend () -> Unit, block: suspend () -> IoResult<Unit>) {
        val handle = startHandle(kind)
        val callback = OperationCallback(kind, onRefresh)
        launchOperation(handle, callback) { OperationOutcome.Finished(block()) }
    }

    fun launchAsking(
        operationType: FileOperationType,
        onRefresh: suspend () -> Unit,
        block: suspend (onProgress: (ProgressPhase) -> Unit, prompts: OperationPrompts) -> IoResult<Unit>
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
                OperationOutcome.Finished(block(progressReporterOf(handle, operationType), prompter))
            } catch (e: UnansweredQuestion) {
                OperationOutcome.Unanswered(operationType, e.kind, e.name)
            }
        }
    }

    /** 진행 보고는 작업이 고른 스레드에서 일시 중단 없이 부르므로, 이 작업의 Job을 잡아 두고 그것으로 취소를 확인한다. */
    private suspend fun progressReporterOf(handle: ProgressHandle, operationType: FileOperationType): (ProgressPhase) -> Unit {
        val job = currentCoroutineContext().job
        return { phase ->
            job.ensureActive()
            val state = ProgressState(operationType, phase)
            handle.set(state)
            notifier.progressNotification(state, handle.instanceId)
        }
    }

    /**
     * 작업의 실패는 결과([IoResult.Failure])로 받는다. 작업이 던진 예외는 구현 오류이지만, 작업 하나 때문에 앱 수명 스코프가 무너지지 않도록 이곳에서만 실패로 바꿔 그 작업만 끝낸다. 결과 보고([callback])는 그 경계 밖에서 한 번만 한다 — 보고 중 예외를 작업 실패로 바꾸면 이미 완료를 알린 작업을 실패로 또 알리게 되므로(#365). Job은 [runningJobs]에 넣은 뒤에 시작한다 — 시작하자마자 취소를 요청해도 찾을 수 있도록.
     */
    private fun launchOperation(
        progressHandle: ProgressHandle,
        callback: OperationCallback,
        work: suspend () -> OperationOutcome
    ) {
        val instanceId = progressHandle.instanceId
        val job = appScope.launch(start = CoroutineStart.LAZY) {
            try {
                val outcome = runWork(instanceId, callback, work)
                // 작업이 끝난 뒤에 온 취소 요청은 결과를 바꾸지 않는다 — 결과 알림·목록 갱신을 끝까지 한다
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

    /**
     * 내부 예외 메시지는 사용자에게 의미가 없으므로 실패 원인에 싣지 않는다(목록 조회의 경계 `FileListFlowProducer.load`와 같은 정책).
     */
    private suspend fun runWork(instanceId: Int, callback: OperationCallback, work: suspend () -> OperationOutcome): OperationOutcome =
        try {
            work()
        } catch (e: CancellationException) {
            // 취소된 코루틴에서도 알림 제거·메시지·목록 갱신을 끝까지 한다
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
        /** 마지막으로 [set]한 진행 상태. 작업 질문에 답한 뒤 진행 알림을 되돌릴 때 쓴다. 작업 스레드에서 쓰고 다른 스레드에서도 읽으므로 @Volatile이다. */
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

        /** 실패 문구의 머리말은 작업으로 정해지므로 함께 담는다. */
        suspend fun onOperationFailed(failure: IoResult.Failure, instanceId: Int) =
            onFailure(NoticeMessage.OperationFailed(kind, failure), instanceId)

        /** 진행 알림은 지우므로, 실패는 보관한 메시지로만 알린다. */
        suspend fun onFailure(message: NoticeMessage, instanceId: Int) {
            notifier.cancelNotification(instanceId)
            notices.report(message)
            onRefresh()
        }

        /** 사용자가 요청한 결과이므로 완료와 같은 종류로 알린다. */
        suspend fun onCancelled(instanceId: Int) {
            notifier.cancelNotification(instanceId)
            notices.report(NoticeMessage.Cancelled(kind))
            onRefresh()
        }
    }
}
