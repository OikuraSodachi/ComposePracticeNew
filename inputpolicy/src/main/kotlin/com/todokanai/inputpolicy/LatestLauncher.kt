package com.todokanai.inputpolicy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * Latest 프리셋: 새 입력이 오면 앞 작업을 취소하고 새 작업을 실행한다(RxJS `switchMap`).
 * 앞 작업과 잠시 함께 도는 동안 지킬 조건과 계약은 inputpolicy README의 프리셋 고르기·프리셋별 계약 절.
 */
class LatestLauncher(private val scope: CoroutineScope) {

    private val latest = AtomicReference<Job?>(null)

    /** 여러 스레드에서 동시에 불러도 마지막으로 등록된 작업 하나만 살아남는다. */
    fun launch(task: suspend () -> Unit) {
        val next = scope.launch(start = CoroutineStart.LAZY) { task() }
        latest.getAndSet(next)?.cancel()
        next.invokeOnCompletion { latest.compareAndSet(next, null) }
        next.start()
    }

    fun cancel() {
        latest.getAndSet(null)?.cancel()
    }
}
