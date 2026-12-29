package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FtpSessionLossTest {

    private var lostCount = 0
    private val session = FtpSession(FakeFtpClient(), Dispatchers.IO, onLost = { lostCount++ })
        .also { runBlocking { it.markLoggedIn(home = null) } }

    @Test
    fun `로그인된 세션의 명령이 응답을 읽지 못하면 끊김을 한 번 알린다`() = runBlocking {
        val result = session.withConnectedClient<Unit> { throw IOException("read timed out") }

        assertEquals(IoResult.ConnectionLost(FailureReason.NoResponse("read timed out")), result)
        assertEquals(1, lostCount)
        assertFalse(session.isReady())
    }

    @Test
    fun `이미 끊긴 세션은 다시 알리지 않는다`() = runBlocking {
        session.withConnectedClient<Unit> { throw IOException("read timed out") }
        session.endUnusableSession()

        assertEquals(1, lostCount)
    }

    @Test
    fun `앱이 닫은 세션의 진행 중 명령이 실패해도 끊김으로 알리지 않는다`() = runBlocking {
        session.close()
        session.endUnusableSession()

        assertEquals(0, lostCount)
    }

    @Test
    fun `서버 거부처럼 결과로 돌아온 실패는 끊김이 아니다`() = runBlocking {
        session.withConnectedClient { IoResult.ItemFailed(FailureReason.IoFailed("550")) }

        assertEquals(0, lostCount)
        assertTrue(session.isReady())
    }

    @Test
    fun `닫힌 세션은 다시 로그인 상태가 되지 않는다`() = runBlocking {
        session.close()

        assertFalse(session.markLoggedIn(home = null))
        assertFalse(session.isReady())
    }

    @Test
    fun `닫은 세션에는 명령을 보내지 않는다`() = runBlocking {
        session.close()
        var sent = false

        val result = session.withConnectedClient { sent = true; IoResult.Done }

        assertEquals(IoResult.ConnectionLost(FailureReason.NotConnected), result)
        assertFalse(sent)
    }

    @Test
    fun `끊긴 세션의 Keep-Alive는 끝난다`() = runBlocking {
        val job = launch { session.keepAlive(10) }
        delay(30)

        session.endUnusableSession()

        withTimeout(1_000) { job.join() }
        assertFalse(job.isCancelled)
    }

    @Test
    fun `취소된 코루틴에서 세션이 끊겨도 끊김 알림은 끝까지 실행된다`() = runBlocking {
        var lost = false
        val slowNotifying = FtpSession(FakeFtpClient(), Dispatchers.IO, onLost = { delay(1); lost = true })
        slowNotifying.markLoggedIn(home = null)

        launch {
            coroutineContext.job.cancel()
            slowNotifying.endUnusableSession()
        }.join()

        assertTrue(lost)
    }

    @Test
    fun `명령이 취소되면 세션을 끝내지 않고 취소를 전파한다`() {
        assertThrows(CancellationException::class.java) {
            runBlocking { session.withConnectedClient<Unit> { throw CancellationException("x") } }
        }

        assertTrue(runBlocking { session.isReady() })
        assertEquals(0, lostCount)
    }

    @Test
    fun `세션을 두 번 닫아도 실패하지 않는다`() = runBlocking {
        session.close()
        session.close()

        assertFalse(session.isReady())
        assertEquals(0, lostCount)
    }
}
