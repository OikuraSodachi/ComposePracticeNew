package com.todokanai.inputpolicy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * Latest 프리셋: 새 입력이 오면 진행 중인 앞 작업을 취소하고 새 작업을 실행하는 실행기(RxJS `switchMap`).
 * 마지막 입력이 이긴다. 앞 작업이 멈추기를 기다리지 않으므로 앞 작업은 잠시 새 작업과 함께 돌 수 있다 — 상태를 쓰는 조건과 쓰지 않는 곳은 inputpolicy README의 프리셋 고르기 절.
 * @param scope 작업을 실행할 코루틴 스코프(보통 viewModelScope)
 */
class LatestLauncher(private val scope: CoroutineScope) {

    /** 마지막으로 요청한 작업. 끝나거나 취소하면 비운다 — 끝난 작업이 붙잡은 값을 다음 실행까지 남기지 않도록. */
    private val latest = AtomicReference<Job?>(null)

    /**
     * 앞 작업을 취소하고 [task]를 바로 실행한다. 여러 스레드에서 동시에 불러도 마지막으로 등록된 작업 하나만 살아남는다.
     * @param task 실행할 작업
     */
    fun launch(task: suspend () -> Unit) {
        // 새 작업을 마지막 작업으로 등록하고 앞 작업을 취소한 뒤 시작한다 — 동시에 두 입력이 와도 둘 중 하나만 살아남도록.
        // 앞 작업이 멈추기를 기다리지 않는다 — 취소에 바로 반응하지 않는 입출력 중이어도 새 작업이 늦어지지 않도록
        val next = scope.launch(start = CoroutineStart.LAZY) { task() }
        latest.getAndSet(next)?.cancel()
        // 그 사이 다른 작업이 등록됐으면 그 작업은 지우지 않는다
        next.invokeOnCompletion { latest.compareAndSet(next, null) }
        next.start()
    }

    /** 진행 중인 작업을 취소하고 새 작업은 시작하지 않는다. 입력이 비거나 결과를 보일 곳이 닫힐 때 쓴다. */
    fun cancel() {
        latest.getAndSet(null)?.cancel()
    }
}
