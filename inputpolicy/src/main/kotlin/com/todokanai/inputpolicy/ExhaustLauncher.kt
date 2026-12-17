package com.todokanai.inputpolicy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Exhaust 프리셋: 앞 작업이 끝날 때까지 들어온 입력은 버린다(RxJS `exhaustMap`).
 * 계약은 inputpolicy README의 프리셋 고르기·프리셋별 계약 절.
 */
class ExhaustLauncher(private val scope: CoroutineScope) {

    private val _isRunning = MutableStateFlow(false)

    /** 작업이 끝나면(실패·취소 포함) false가 된다. */
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    /** 실행 중인 작업이 없을 때만 [task]를 실행한다. */
    fun launch(task: suspend () -> Unit) {
        if (!_isRunning.compareAndSet(expect = false, update = true)) return
        scope.launch { task() }.invokeOnCompletion { _isRunning.value = false }
    }
}
