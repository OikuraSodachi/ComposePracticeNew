package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.repository.ProgressListener

class IndeterminateProgressReporter internal constructor(
    private val onProgress: ProgressListener,
    private val throttle: ProgressThrottle = ProgressThrottle()
) {
    fun report(phase: () -> IndeterminatePhase) {
        if (throttle.markReportIfDue(null)) onProgress(phase())
    }
}
