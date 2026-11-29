package com.todokanai.inputpolicy

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** [LatestLauncher]가 새 입력이 오면 앞 작업을 취소하고, 앞 작업이 멈추기를 기다리지 않고 새 작업을 시작하는지 검증하는 단위 테스트. */
@OptIn(ExperimentalCoroutinesApi::class)
class LatestLauncherTest {

    @Test
    fun `새 실행은 진행 중인 앞 작업에 취소를 요청한 뒤 시작된다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        val events = mutableListOf<String>()

        launcher.launch {
            try {
                awaitCancellation()
            } finally {
                events += "first cancelled"
            }
        }
        launcher.launch { events += "second" }

        // Unconfined는 취소된 앞 작업의 finally를 cancel() 안에서 바로 돌리므로, 이 순서는 취소 요청이 시작보다 먼저임을 보인다
        assertEquals(listOf("first cancelled", "second"), events)
    }

    @Test
    fun `결과가 준비된 뒤 취소된 앞 작업은 상태를 쓰지 않는다`() = runTest(StandardTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        val firstResult = CompletableDeferred<String>()
        val written = mutableListOf<String>()

        launcher.launch { written += firstResult.await() }
        runCurrent()
        // 앞 작업이 돌아올 준비가 됐지만 아직 다시 돌지 않은 사이에 새 입력이 온다
        firstResult.complete("first")
        launcher.launch { written += "second" }
        // advanceUntilIdle은 backgroundScope의 작업이 남아도 멈추므로 지금 시각의 작업을 모두 돌린다
        runCurrent()

        assertEquals(listOf("second"), written)
    }

    @Test
    fun `새 작업은 앞 작업이 멈추기를 기다리지 않고 시작한다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        val cleanupGate = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()

        launcher.launch {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) { cleanupGate.await() }
                events += "first cleaned up"
            }
        }
        launcher.launch { events += "second" }

        assertEquals(listOf("second"), events)
        cleanupGate.complete(Unit)
        assertEquals(listOf("second", "first cleaned up"), events)
    }

    @Test
    fun `끝난 작업 뒤의 실행은 그대로 실행된다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        var runs = 0

        repeat(2) { launcher.launch { runs++ } }

        assertEquals(2, runs)
    }

    @Test
    fun `취소하면 진행 중인 작업만 멈추고 새 작업은 시작하지 않는다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        val events = mutableListOf<String>()

        launcher.launch {
            try {
                awaitCancellation()
            } finally {
                events += "cancelled"
            }
        }
        launcher.cancel()

        assertEquals(listOf("cancelled"), events)
    }

    @Test
    fun `취소한 뒤의 실행은 그대로 실행된다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        var runs = 0

        launcher.cancel()
        launcher.launch { runs++ }

        assertEquals(1, runs)
    }

    // 검증 범위: 동시 실행에서 앞 작업의 취소가 빠지지 않는지만 본다. 등록과 앞 작업 꺼내기의 원자성(getAndSet)은 경쟁 구간이 몇 명령어뿐이라
    // 테스트로는 확률적으로만 잡히므로 코드 리뷰로 보장한다
    @Test
    fun `여러 스레드에서 동시에 실행해도 하나만 살아남는다`() {
        val scopeJob = Job()
        val launcher = LatestLauncher(CoroutineScope(scopeJob + Dispatchers.Default))
        val threadCount = 8
        val ready = CountDownLatch(threadCount)
        val go = CountDownLatch(1)

        try {
            val threads = List(threadCount) {
                thread {
                    ready.countDown()
                    go.await()
                    launcher.launch { awaitCancellation() }
                }
            }
            ready.await()
            go.countDown()
            threads.forEach { it.join() }

            // 취소된 작업이 모두 끝날 때까지 기다린다
            runBlocking {
                withTimeout(5_000) {
                    while (scopeJob.children.count() > 1) delay(10)
                }
            }
            val survivors = scopeJob.children.toList()
            assertEquals(1, survivors.size)
            assertTrue(survivors.single().isActive)
        } finally {
            scopeJob.cancel()
        }
    }
}
