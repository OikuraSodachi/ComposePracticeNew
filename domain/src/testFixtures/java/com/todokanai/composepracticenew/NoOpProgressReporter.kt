package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.repository.ProgressReporter

object NoOpProgressReporter : ProgressReporter {
    override fun setProgressState(instanceId: Int, state: ProgressState) {}
    override fun removeProgress(instanceId: Int) {}
}
