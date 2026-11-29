package com.todokanai.inputpolicy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * Latest 프리셋: 새 입력이 오면 진행 중인 앞 작업을 취소하고 새 작업을 실행하는 실행기(RxJS `switchMap`, `collectLatest`).
 * 마지막 입력이 이긴다. 검색어처럼 값이 바뀌는 입력에 쓴다 — 같은 입력의 반복이 아니라 마지막 값만 맞는 입력.
 * @param scope 작업을 실행할 코루틴 스코프(보통 viewModelScope)
 */
class LatestLauncher(private val scope: CoroutineScope) {

    /** 마지막으로 요청한 작업. */
    private val latest = AtomicReference<Job?>(null)

    /**
     * 앞 작업을 취소하고 [task]를 실행한다.
     * 새 작업은 앞 작업이 취소를 마칠 때까지 기다린 뒤 시작한다 — 취소 중인 앞 작업의 정리(finally)와 새 작업이 겹쳐 상태를 덮어쓰지 않도록.
     * 새 작업을 마지막 작업으로 등록한 뒤 시작한다 — 동시에 두 입력이 와도 둘 중 하나만 살아남는다.
     * @param task 실행할 작업
     */
    fun launch(task: suspend () -> Unit) {
        var previous: Job? = null
        val next = scope.launch(start = CoroutineStart.LAZY) {
            previous?.cancelAndJoin()
            task()
        }
        previous = latest.getAndSet(next)
        next.start()
    }
}
