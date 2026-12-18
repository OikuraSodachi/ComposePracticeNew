package com.todokanai.composepracticenew.data.ftp

import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable

class DataCommandRunnerCancelCleanupTest {

    private val client = FakeFtpClient()

    @Test
    fun `상태 잠금을 다른 작업이 쥐고 있어도 취소된 정리가 정리 명령을 보내고 결과를 돌려준다`() = runBlocking {
        val stateLock = Mutex(locked = true)
        val runner = DataCommandRunner(StateLockedSession(stateLock))
        var cleanupSent = false
        var result: CancelCleanup? = null

        val cancelled = launch {
            coroutineContext.job.cancel()
            result = runner.cleanUpAfterCancel(client) { cleanupSent = true; true }
        }
        yield()
        stateLock.unlock()
        cancelled.join()

        assertTrue(cleanupSent)
        assertEquals(CancelCleanup.Done, result)
    }

    private class StateLockedSession(private val stateLock: Mutex) : FtpDataCommandSession {
        override fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S> =
            error("정리 테스트는 데이터 연결을 열지 않는다")
        override suspend fun endUnusableSession() {}
        override suspend fun isReady(): Boolean = stateLock.withLock { true }
    }
}
