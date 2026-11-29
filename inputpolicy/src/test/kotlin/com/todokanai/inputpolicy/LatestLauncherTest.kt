package com.todokanai.inputpolicy

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

/** [LatestLauncher]가 새 입력이 오면 앞 작업을 취소하고, 앞 작업의 정리가 끝난 뒤 새 작업을 시작하는지 검증하는 단위 테스트. */
@OptIn(ExperimentalCoroutinesApi::class)
class LatestLauncherTest {

    @Test
    fun `새 실행은 진행 중인 앞 작업을 취소하고 실행된다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        val events = mutableListOf<String>()

        launcher.launch {
            try {
                events += "first"
                awaitCancellation()
            } finally {
                events += "first cancelled"
            }
        }
        launcher.launch { events += "second" }

        assertEquals(listOf("first", "first cancelled", "second"), events)
    }

    @Test
    fun `새 작업은 앞 작업의 정리가 끝날 때까지 시작하지 않는다`() = runTest(UnconfinedTestDispatcher()) {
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

        assertEquals(emptyList<String>(), events)
        cleanupGate.complete(Unit)
        assertEquals(listOf("first cleaned up", "second"), events)
    }

    @Test
    fun `끝난 작업 뒤의 실행은 그대로 실행된다`() = runTest(UnconfinedTestDispatcher()) {
        val launcher = LatestLauncher(backgroundScope)
        var runs = 0

        repeat(2) { launcher.launch { runs++ } }

        assertEquals(2, runs)
    }
}
