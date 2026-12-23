package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.repository.ProgressListener

class PreparationProgressReporter internal constructor(
    private val reporter: IndeterminateProgressReporter
) {
    internal constructor(onProgress: ProgressListener) : this(IndeterminateProgressReporter(onProgress))

    private var foundEntries = 0

    fun onEntryFound(name: String) {
        foundEntries++
        reporter.report { IndeterminatePhase.Preparing(foundEntries, name) }
    }
}
