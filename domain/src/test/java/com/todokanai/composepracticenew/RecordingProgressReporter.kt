package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.repository.ProgressReporter
import kotlinx.coroutines.flow.MutableStateFlow

internal class RecordingProgressReporter : ProgressReporter {
    val registrationOrder = mutableListOf<Int>()
    val progressMap = MutableStateFlow<Map<Int, ProgressState>>(emptyMap())
    override fun setProgressState(instanceId: Int, state: ProgressState) {
        if (instanceId !in progressMap.value) registrationOrder += instanceId
        progressMap.value = progressMap.value + (instanceId to state)
    }
    override fun removeProgress(instanceId: Int) {
        progressMap.value = progressMap.value - instanceId
    }
}
