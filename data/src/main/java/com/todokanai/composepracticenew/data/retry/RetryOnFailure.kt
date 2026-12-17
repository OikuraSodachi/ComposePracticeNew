package com.todokanai.composepracticenew.data.retry

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withTimeoutOrNull

private const val INITIAL_RETRY_DELAY_MS = 1_000L
private const val MAX_RETRY_DELAY_MS = 30_000L
private const val MAX_BACKOFF_SHIFT = 5

/**
 * [isRecoverable]인 실패면 1초부터 두 배씩 최대 30초까지 기다렸다가 다시 수집한다. 그 밖의 실패는 그대로 전파한다.
 * 값을 받은 뒤 처음 실패할 때만 [onFailure]를 부르고, 대기 시간도 값을 받을 때마다 처음부터 다시 센다.
 * 기다리는 동안 [successes]가 바뀌면 타이머를 기다리지 않고 다시 수집한다 — 다른 접근이 성공했다면 저장소가 이미 회복해 있다.
 */
internal fun <T> Flow<T>.retryOnFailure(
    successes: StateFlow<Long>,
    isRecoverable: (Throwable) -> Boolean,
    onFailure: suspend FlowCollector<T>.(Throwable) -> Unit
): Flow<T> = flow {
    /** retryWhen의 attempt는 수집 전체에서 세어 회복해도 0으로 돌아가지 않으므로 따로 센다. */
    var failuresSinceSuccess = 0L
    /** 기다림에서 깰 때마다 갱신해 같은 성공으로 거듭 깨지 않는다. */
    var seenSuccesses = successes.value
    emitAll(
        onEach {
            failuresSinceSuccess = 0L
            seenSuccesses = successes.value
        }.retryWhen { cause, _ ->
            if (!isRecoverable(cause)) return@retryWhen false
            if (failuresSinceSuccess == 0L) onFailure(cause)
            awaitRetry(successes, retryDelayMillis(failuresSinceSuccess++), seenSuccesses)
            seenSuccesses = successes.value
            true
        }
    )
}

private suspend fun awaitRetry(successes: StateFlow<Long>, delayMillis: Long, seen: Long) {
    withTimeoutOrNull(delayMillis) { successes.first { it != seen } }
}

private fun retryDelayMillis(attempt: Long): Long =
    minOf(INITIAL_RETRY_DELAY_MS shl attempt.coerceAtMost(MAX_BACKOFF_SHIFT.toLong()).toInt(), MAX_RETRY_DELAY_MS)
