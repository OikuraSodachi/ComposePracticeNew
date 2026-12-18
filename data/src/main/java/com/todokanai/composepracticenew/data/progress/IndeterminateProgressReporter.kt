package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase

class IndeterminateProgressReporter internal constructor(
    private val onProgress: (ProgressPhase) -> Unit,
    private val throttle: ProgressThrottle = ProgressThrottle()
) {
    fun report(phase: () -> IndeterminatePhase) {
        if (throttle.markReportIfDue(null)) onProgress(phase())
    }
}
