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

internal fun <T, E : Any> Flow<T>.retryOnFailure(
    successes: StateFlow<Long>,
    recoverableFailureOf: (Throwable) -> E?,
    onFailure: suspend FlowCollector<T>.(failure: E, isFirstSinceValue: Boolean) -> Unit
): Flow<T> = flow {
    var failuresSinceSuccess = 0L
    var lastSeenSuccesses = successes.value
    emitAll(
        onEach {
            failuresSinceSuccess = 0L
            lastSeenSuccesses = successes.value
        }.retryWhen { cause, _ ->
            val failure = recoverableFailureOf(cause) ?: return@retryWhen false
            onFailure(failure, failuresSinceSuccess == 0L)
            awaitRetry(successes, retryDelayMillis(failuresSinceSuccess++), lastSeenSuccesses)
            lastSeenSuccesses = successes.value
            true
        }
    )
}

private suspend fun awaitRetry(successes: StateFlow<Long>, delayMillis: Long, seen: Long) {
    withTimeoutOrNull(delayMillis) { successes.first { it != seen } }
}

private fun retryDelayMillis(attempt: Long): Long =
    minOf(INITIAL_RETRY_DELAY_MS shl attempt.coerceAtMost(MAX_BACKOFF_SHIFT.toLong()).toInt(), MAX_RETRY_DELAY_MS)
