package com.todokanai.inputpolicy

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExhaustLauncherTest {

    @Test
    fun `작업이 기다리는 동안 들어온 실행은 버린다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = ExhaustLauncher(backgroundScope)
        val gate = CompletableDeferred<Unit>()
        var runs = 0

        repeat(2) { launcher.launch { runs++; gate.await() } }

        assertEquals(1, runs)
        assertTrue(launcher.isRunning.value)
    }

    @Test
    fun `작업이 끝나면 다음 실행을 받는다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = ExhaustLauncher(backgroundScope)
        val gate = CompletableDeferred<Unit>()
        var runs = 0

        launcher.launch { runs++; gate.await() }
        gate.complete(Unit)
        launcher.launch { runs++ }

        assertEquals(2, runs)
        assertFalse(launcher.isRunning.value)
    }

    @Test
    fun `시작한 작업은 돌려주고 버린 실행은 null을 돌려준다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = ExhaustLauncher(backgroundScope)

        val started = launcher.launch { CompletableDeferred<Unit>().await() }

        assertEquals(true, started?.isActive)
        assertEquals(null, launcher.launch {})
    }

    @Test
    fun `돌려받은 작업을 취소하면 작업이 멈춘 뒤에 다음 실행을 받는다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = ExhaustLauncher(backgroundScope)
        val stopping = CompletableDeferred<Unit>()
        var runs = 0
        val started = launcher.launch {
            try {
                CompletableDeferred<Unit>().await()
            } finally {
                withContext(NonCancellable) { stopping.await() }
            }
        }

        started?.cancel()
        launcher.launch { runs++ }
        assertEquals(0, runs)

        stopping.complete(Unit)
        launcher.launch { runs++ }
        assertEquals(1, runs)
    }

    @Test
    fun `스코프가 이미 취소돼 본문이 실행되지 않아도 실행 중 표시를 내린다`() = runTest(UnconfinedTestDispatcher()) {
        // 테스트 스케줄러의 디스패처를 쓴다 — 취소된 코루틴도 디스패치되어야 완료되므로, 기본 디스패처면 확인 시점에 아직 끝나지 않는다
        val cancelled = CoroutineScope(Job().apply { cancel() } + UnconfinedTestDispatcher(testScheduler))
        val launcher = ExhaustLauncher(cancelled)
        var runs = 0

        launcher.launch { runs++ }

        assertEquals(0, runs)
        assertFalse(launcher.isRunning.value)
    }
}
