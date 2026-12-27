package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal class RemainingTimeEstimator(private val timeSource: TimeSource.WithComparableMarks) {

    private val samples = ArrayDeque<Sample>()
    private var lastAdvance: Sample? = null

    fun estimateAfter(phase: ProgressPhase): Duration? {
        val workload = workloadOf(phase)
        if (workload == null) {
            reset()
            return null
        }
        if (isStalled()) reset()
        val current = Sample(timeSource.markNow(), workload.processed)
        add(current)
        return remainingTimeOf(workload, current)
    }

    fun isStalled(): Boolean = lastAdvance?.let { it.at.elapsedNow() >= STALL_AFTER } ?: false

    fun reset() {
        samples.clear()
        lastAdvance = null
    }

    private fun add(current: Sample) {
        if (lastAdvance.let { it == null || current.processed > it.processed }) lastAdvance = current
        if (samples.isEmpty() || current.at - samples.last().at >= SAMPLE_INTERVAL) samples.addLast(current)
        while (samples.size > 1 && current.at - samples[1].at >= WINDOW) samples.removeFirst()
    }

    private fun remainingTimeOf(workload: Workload, current: Sample): Duration? {
        val base = samples.first()
        val elapsed = current.at - base.at
        val advanced = current.processed - base.processed
        if (workload.left <= 0 || advanced <= 0 || elapsed < MIN_OBSERVATION) return null
        return elapsed * (workload.left.toDouble() / advanced)
    }

    private fun workloadOf(phase: ProgressPhase): Workload? = when (phase) {
        ProgressPhase.Starting, is IndeterminatePhase -> null
        is ProgressPhase.Counted -> Workload((phase.processed - phase.passedOver).toLong(), (phase.total - phase.processed).toLong())
        is ProgressPhase.Bytes -> when (val amount = phase.amount) {
            is ByteAmount.Known -> Workload(phase.writtenBytes - phase.passedOverBytes, amount.totalBytes - phase.writtenBytes)
            is ByteAmount.PartlyUnknown -> null
        }
    }

    private class Workload(val processed: Long, val left: Long)

    private class Sample(val at: ComparableTimeMark, val processed: Long)

    private companion object {
        val WINDOW: Duration = 10.seconds
        val MIN_OBSERVATION: Duration = 3.seconds
        val STALL_AFTER: Duration = 5.seconds
        val SAMPLE_INTERVAL: Duration = 250.milliseconds
    }
}
