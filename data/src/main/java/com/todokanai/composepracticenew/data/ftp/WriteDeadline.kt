package com.todokanai.composepracticenew.data.ftp

import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

internal class WriteDeadline(
    scheduler: ScheduledExecutorService,
    timeoutMillis: Long,
    private val onExpire: () -> Unit
) {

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
