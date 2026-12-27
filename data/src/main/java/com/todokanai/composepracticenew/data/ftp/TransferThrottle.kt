package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.TransferRateLimit
import kotlinx.coroutines.delay
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal class TransferThrottle(
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val currentLimit: suspend () -> TransferRateLimit
) {
    private val lock = Any()
    private var nextStart: ComparableTimeMark? = null

    suspend fun chunkSize(): Int = when (currentLimit()) {
        TransferRateLimit.Unlimited -> TRANSFER_BUFFER_SIZE
        is TransferRateLimit.BytesPerSecond -> LIMITED_CHUNK_SIZE
    }

    suspend fun awaitTurn(bytes: Int) {
        when (val limit = currentLimit()) {
            TransferRateLimit.Unlimited -> Unit
            is TransferRateLimit.BytesPerSecond -> delay(reserve(bytes, limit))
        }
    }

    private fun reserve(bytes: Int, limit: TransferRateLimit.BytesPerSecond): Duration = synchronized(lock) {
        val now = timeSource.markNow()
        val start = nextStart?.let { maxOf(it, now - MAX_UNUSED) } ?: now
        nextStart = start + (bytes.toDouble() / limit.value).seconds
        start - now
    }

    companion object {
        const val LIMITED_CHUNK_SIZE = 16 * 1024
        val MAX_UNUSED: Duration = 100.milliseconds
    }
}
