package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ProgressState

/**
 * 인스턴스 ID를 발급하는 FileOperationOrchestrator만 주입받는다 — 읽는 쪽이 발급하지 않은 ID로 진행 상태를 쓰지 못하도록(#444).
 */
interface ProgressReporter {
    fun setProgressState(instanceId: Int, state: ProgressState)

    fun removeProgress(instanceId: Int)
}
