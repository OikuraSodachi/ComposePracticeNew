package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase

/**
 * 퍼센트 없이 보이는 단계([IndeterminatePhase])의 진행을 [throttle]의 시간 간격마다 보고한다.
 * 퍼센트를 낼 수 없는 단계에서도 일하는 동안 계속 불러야 취소가 듣는다([ProgressPhase], #284, #418).
 * 부를 때마다 보고하면 알림 갱신이 몰리므로 간격이 지났을 때만 보고한다.
 */
class IndeterminateProgressReporter internal constructor(
    private val onProgress: (ProgressPhase) -> Unit,
    private val throttle: ProgressThrottle = ProgressThrottle()
) {
    fun report(phase: () -> IndeterminatePhase) {
        if (throttle.markReportIfDue(null)) onProgress(phase())
    }
}
