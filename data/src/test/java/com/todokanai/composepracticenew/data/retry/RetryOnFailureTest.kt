package com.todokanai.composepracticenew.data.retry

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RetryOnFailureTest {

    private val successes = MutableStateFlow(0L)

    /** [outcomes]를 수집마다 하나씩 꺼내, 예외면 던지고 값이면 내보낸 뒤 끝나는 Flow. */
    private fun sourceOf(vararg outcomes: Any) = ArrayDeque(outcomes.toList()).let { queue ->
        flow {
            when (val next = queue.removeFirst()) {
                is Throwable -> throw next
                else -> emit(next as Int)
            }
        }
    }

    @Test
    fun `실패가 이어지는 동안 onFailure는 한 번만 부르고 1초부터 두 배씩 기다린다`() = runTest {
        val failures = mutableListOf<Throwable>()
        val emitted = mutableListOf<Int>()
        val source = sourceOf(IOException(), IOException(), 1)
        val job = launch {
            source.retryOnFailure(successes, isRecoverable = { it is IOException }) { failures += it }.take(1).toList(emitted)
        }

        advanceTimeBy(1_000 + 1_999)
        runCurrent()
        assertEquals(emptyList<Int>(), emitted)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(1), emitted)
        assertEquals(1, failures.size)
        job.join()
    }

    @Test
    fun `값을 받은 뒤 다시 실패하면 onFailure를 다시 부르고 대기를 1초부터 센다`() = runTest {
        val failures = mutableListOf<Throwable>()
        val emitted = mutableListOf<Int>()
        // 값을 내보낸 수집은 뒤이어 실패한다 — 마지막 값만 실패 없이 끝난다
        val queue = ArrayDeque(listOf<Any>(IOException(), IOException(), 1, 2))
        val restartable = flow {
            when (val next = queue.removeFirst()) {
                is Throwable -> throw next
                else -> {
                    emit(next as Int)
                    if (queue.isNotEmpty()) throw IOException()
                }
            }
        }
        val job = launch {
            restartable.retryOnFailure(successes, isRecoverable = { it is IOException }) { failures += it }.take(2).toList(emitted)
        }

        advanceTimeBy(1_000 + 2_000 + 1)
        runCurrent()
        assertEquals(listOf(1), emitted)

        advanceTimeBy(1_000 + 1)
        runCurrent()
        assertEquals(listOf(1, 2), emitted)
        assertEquals(2, failures.size)
        job.join()
    }

    @Test
    fun `기다리는 동안 successes가 바뀌면 타이머를 기다리지 않고 다시 수집한다`() = runTest {
        val emitted = mutableListOf<Int>()
        val source = sourceOf(IOException(), 1)
        val job = launch {
            source.retryOnFailure(successes, isRecoverable = { it is IOException }) {}.take(1).toList(emitted)
        }

        advanceTimeBy(500)
        runCurrent()
        successes.value++
        runCurrent()

        assertEquals(listOf(1), emitted)
        job.join()
    }

    @Test
    fun `isRecoverable이 아닌 실패는 다시 수집하지 않고 전파한다`() = runTest {
        val failures = mutableListOf<Throwable>()
        val source = sourceOf(IllegalStateException(), 1)

        val error = runCatching { source.retryOnFailure(successes, isRecoverable = { it is IOException }) { failures += it }.toList() }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertEquals(emptyList<Throwable>(), failures)
    }
}
