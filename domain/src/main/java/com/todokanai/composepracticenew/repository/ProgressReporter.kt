package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ProgressState

interface ProgressReporter {
    fun setProgressState(instanceId: Int, state: ProgressState)

    fun removeProgress(instanceId: Int)
}
