package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.TransferRateLimit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class TransferThrottleTest {

    private var limit: TransferRateLimit = TransferRateLimit.BytesPerSecond(CHUNK * 10L)

    @Test
    fun `제한하면 평균 속도가 상한을 따른다`() = runTest {
        val throttle = throttle()

        repeat(101) { throttle.awaitTurn(CHUNK) }

        assertEquals(10_000L, currentTime)
    }

    @Test
    fun `함께 쓰는 전송들의 합계가 상한을 따른다`() = runTest {
        val throttle = throttle()

        List(4) { launch { repeat(25) { throttle.awaitTurn(CHUNK) } } }.joinAll()

        assertEquals(9_900L, currentTime)
    }

    @Test
    fun `제한하지 않으면 기다리지 않고 큰 단위로 나른다`() = runTest {
        limit = TransferRateLimit.Unlimited
        val throttle = throttle()

        repeat(1_000) { throttle.awaitTurn(TRANSFER_BUFFER_SIZE) }

        assertEquals(0L, currentTime)
        assertEquals(TRANSFER_BUFFER_SIZE, throttle.chunkSize())
    }

    @Test
    fun `쉬는 동안 쓰지 않은 몫은 정해진 만큼만 모은다`() = runTest {
        val throttle = throttle()
        throttle.awaitTurn(CHUNK)
        delay(60_000)
        val resumed = currentTime

        repeat(11) { throttle.awaitTurn(CHUNK) }

        assertEquals(1_000L - TransferThrottle.MAX_UNUSED.inWholeMilliseconds, currentTime - resumed)
    }

    @Test
    fun `도중에 바꾼 상한은 다음 차례부터 적용된다`() = runTest {
        val throttle = throttle()
        repeat(11) { throttle.awaitTurn(CHUNK) }
        assertEquals(1_000L, currentTime)

        limit = TransferRateLimit.BytesPerSecond(CHUNK * 100L)
        repeat(101) { throttle.awaitTurn(CHUNK) }
        assertEquals(1_000L + 100 + 1_000, currentTime)

        limit = TransferRateLimit.Unlimited
        repeat(100) { throttle.awaitTurn(CHUNK) }
        assertEquals(2_100L, currentTime)
    }

    @Test
    fun `차례를 기다리는 중에 취소된다`() = runTest {
        limit = TransferRateLimit.BytesPerSecond(1)
        val throttle = throttle()
        throttle.awaitTurn(CHUNK)
        val waiting = launch { throttle.awaitTurn(CHUNK) }
        runCurrent()
        assertTrue(waiting.isActive)

        waiting.cancelAndJoin()

        assertEquals(0L, currentTime)
    }

    private fun TestScope.throttle() = TransferThrottle(testScheduler.timeSource) { limit }

    private companion object {
        const val CHUNK = TransferThrottle.LIMITED_CHUNK_SIZE
    }
}
