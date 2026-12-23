package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ProgressPhase

/**
 * 작업을 실행하는 구현이 진행 단계를 알리는 통로.
 * 작업이 취소되면 CancellationException을 던진다. 구현은 그것을 잡아 결과로 바꾸지 않고, 쓰던 것을 정리한 뒤 전파한다.
 */
fun interface ProgressListener {
    operator fun invoke(phase: ProgressPhase)
}
