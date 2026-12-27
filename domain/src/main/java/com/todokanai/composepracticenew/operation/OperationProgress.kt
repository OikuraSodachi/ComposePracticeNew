package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal class OperationProgress(
    val instanceId: Int,
    private val operationType: FileOperationType,
    private val progressReporter: ProgressReporter,
    private val notifier: FileOperationNotifier,
    private val estimator: RemainingTimeEstimator
) {
    private val lock = Any()

    private var latest = ProgressState(operationType, ProgressPhase.Starting)

    fun start() = synchronized(lock) { record(latest) }

    fun report(phase: ProgressPhase) = synchronized(lock) {
        record(ProgressState(operationType, phase, estimator.estimateAfter(phase)))
        notifyLatest()
    }

    fun onAwaitingAnswer(kind: QuestionKind) = synchronized(lock) {
        discardEstimate()
        notifier.awaitingAnswerNotification(operationType, kind, instanceId)
    }

    fun onAnswered() = synchronized(lock) { notifyLatest() }

    suspend fun clearEstimateWheneverStalled(): Nothing {
        while (true) {
            delay(STALL_CHECK_INTERVAL)
            clearStalledEstimate()
        }
    }

    private fun clearStalledEstimate() = synchronized(lock) {
        if (latest.remaining != null && estimator.isStalled()) {
            discardEstimate()
            notifyLatest()
        }
    }

    private fun discardEstimate() {
        estimator.reset()
        record(latest.copy(remaining = null))
    }

    private fun record(state: ProgressState) {
        latest = state
        progressReporter.setProgressState(instanceId, state)
    }

    private fun notifyLatest() = notifier.progressNotification(latest, instanceId)

    private companion object {
        val STALL_CHECK_INTERVAL: Duration = 1.seconds
    }
}
