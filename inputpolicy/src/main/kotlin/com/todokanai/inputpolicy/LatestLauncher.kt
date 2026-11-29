package com.todokanai.inputpolicy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/**
 * Latest 프리셋: 새 입력이 오면 진행 중인 앞 작업을 취소하고 새 작업을 실행하는 실행기(RxJS `switchMap`).
 * 마지막 입력이 이긴다. 검색어처럼 값이 바뀌는 입력에 쓴다 — 같은 입력의 반복이 아니라 마지막 값만 맞는 입력.
 * 앞 작업이 멈추기를 기다리지 않고 새 작업을 바로 시작한다 — 취소에 바로 반응하지 않는 입출력 중이어도 새 작업이 늦어지지 않도록.
 * 그래서 앞 작업은 취소를 확인하는 지점(suspend 지점)에 이를 때까지 새 작업과 함께 돌 수 있다. 상태는 취소를 부르는 스레드(보통 메인)에서
 * suspend 지점을 지난 뒤 쓰면 앞 작업의 결과가 새 작업의 결과를 덮어쓰지 않는다 — 돌아오는 자리에서 취소를 확인해 쓰기 전에 멈추므로.
 * 정리 코드(finally·NonCancellable)에서 상태를 쓰거나, 동시에 하나만 써야 하는 자원(연결 하나짜리 세션, 같은 파일 쓰기)을 쓰는 작업에는 그 보장이 없다.
 * @param scope 작업을 실행할 코루틴 스코프(보통 viewModelScope)
 */
class LatestLauncher(private val scope: CoroutineScope) {

    /** 마지막으로 요청한 작업. */
    private val latest = AtomicReference<Job?>(null)

    /**
     * 앞 작업을 취소하고 [task]를 바로 실행한다.
     * 새 작업을 마지막 작업으로 등록하고 앞 작업을 취소한 뒤 시작한다 — 동시에 두 입력이 와도 둘 중 하나만 살아남는다.
     * @param task 실행할 작업
     */
    fun launch(task: suspend () -> Unit) {
        val next = scope.launch(start = CoroutineStart.LAZY) { task() }
        latest.getAndSet(next)?.cancel()
        next.start()
    }
}
