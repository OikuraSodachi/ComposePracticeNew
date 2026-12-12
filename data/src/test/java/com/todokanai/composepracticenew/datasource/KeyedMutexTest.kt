package com.todokanai.composepracticenew.datasource

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** [KeyedMutex]가 다른 키끼리 기다리지 않고, 기다리던 호출이 취소되면 기다림을 끝내는지 검증하는 단위 테스트. */
class KeyedMutexTest {

    private val mutex = KeyedMutex<String>()

    @Test
    fun `다른 키의 잠금은 서로 기다리지 않는다`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val holder = launch { mutex.withLock("a") { release.await() } }
        yield()

        assertEquals(1, withTimeout(TIMEOUT_MILLIS) { mutex.withLock("b") { 1 } })

        release.complete(Unit)
        holder.join()
    }

    @Test
    fun `같은 키를 기다리다 취소되면 기다림을 끝내고 그 뒤에도 같은 키를 잠글 수 있다`() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val holder = launch { mutex.withLock("a") { release.await() } }
        yield()
        val waiter = launch { mutex.withLock("a") { fail("취소된 호출이 실행됐다") } }
        yield()

        withTimeout(TIMEOUT_MILLIS) { waiter.cancelAndJoin() }
        assertTrue(waiter.isCancelled)

        release.complete(Unit)
        holder.join()
        assertEquals(1, withTimeout(TIMEOUT_MILLIS) { mutex.withLock("a") { 1 } })
    }

    private companion object {
        const val TIMEOUT_MILLIS = 1_000L
    }
}
