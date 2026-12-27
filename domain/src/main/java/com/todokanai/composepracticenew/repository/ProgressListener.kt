package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ProgressPhase

/**
 * 작업을 실행하는 구현이 진행 단계를 알리는 통로.
 * 할 일이 남은 동안의 보고([invoke])는 작업이 취소되었으면 CancellationException을 던진다. 작업의 구현은 그것을 잡아 결과로 바꾸지 않고, 쓰던 것을 정리한 뒤 전파한다.
 */
fun interface ProgressListener {
    operator fun invoke(phase: ProgressPhase)

    /**
     * 항목 하나나 작업 전체를 마친 뒤의 보고. 마지막 항목이면 남은 일이 없으므로 취소를 던지지 않는다.
     * 남은 항목이 있으면 작업의 구현이 다음 항목을 시작하기 전에 취소를 확인한다.
     * [invoke]가 취소를 던지는 리스너는 이 함수를 재정의한다.
     */
    fun afterItem(phase: ProgressPhase) = invoke(phase)
}
