package com.todokanai.composepracticenew.data.ftp

import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** 어느 쪽이 먼저인지 상태로 가린다 — 예약 취소(`Future.cancel`)의 반환값은 이미 실행 중인 예약에도 true일 수 있어 그것으로는 알 수 없다. */
internal class WriteDeadline(
    scheduler: ScheduledExecutorService,
    timeoutMillis: Long,
    private val onExpire: () -> Unit
) {

    /** 결과를 정한 쪽. 쓰기 스레드와 감시 스레드가 함께 바꾸므로 원자 값으로 두고, [State.PENDING]에서 먼저 바꾼 쪽만 이긴다. */
    private val state = AtomicReference(State.PENDING)
    private val expiry: ScheduledFuture<*> = scheduler.schedule(Runnable { expire() }, timeoutMillis, TimeUnit.MILLISECONDS)

    val expired: Boolean
        get() = state.get() == State.EXPIRED

    fun finish() {
        state.compareAndSet(State.PENDING, State.FINISHED)
        expiry.cancel(false)
    }

    private fun expire() {
        if (state.compareAndSet(State.PENDING, State.EXPIRED)) onExpire()
    }

    private enum class State {
        PENDING,
        FINISHED,
        EXPIRED
    }
}
