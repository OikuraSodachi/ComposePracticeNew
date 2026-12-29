package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executors

class FtpSessionDispatcherTest {

    private val ioDispatcher = Executors.newSingleThreadExecutor { Thread(it, IO_THREAD) }.asCoroutineDispatcher()

    private val client = ThreadRecordingClient()

    private val session = FtpSession(client, ioDispatcher).also { runBlocking { it.markLoggedIn(home = null) } }

    @After
    fun tearDown() = ioDispatcher.close()

    @Test
    fun `NOOP은 부른 스레드가 아니라 주입한 디스패처에서 보낸다`() {
        runBlocking { session.sendNoOp() }

        assertEquals(listOf("NOOP" to IO_THREAD), client.calls)
    }

    @Test
    fun `쓸 수 없는 세션은 부른 스레드가 아니라 주입한 디스패처에서 끊는다`() {
        runBlocking { session.endUnusableSession() }

        assertEquals(listOf("disconnect" to IO_THREAD), client.calls)
    }

    @Test
    fun `다른 디스패처에서 취소된 명령도 연결이 끊긴 결과를 돌려준다`() = runBlocking {
        var result: IoResult<Unit>? = null

        launch {
            val caller = coroutineContext.job
            result = session.withConnectedClient {
                caller.cancel()
                throw IOException("read timed out")
            }
        }.join()

        assertEquals(IoResult.ConnectionLost(FailureReason.NoResponse("read timed out")), result)
    }

    private class ThreadRecordingClient : SessionFtpClient() {
        val calls = mutableListOf<Pair<String, String>>()

        override fun isConnected(): Boolean = true

        override fun sendNoOp(): Boolean {
            record("NOOP")
            return true
        }

        override fun disconnect() = record("disconnect")

        private fun record(call: String) {
            calls += call to Thread.currentThread().name.substringBefore(" @")
        }
    }

    private companion object {
        const val IO_THREAD = "ftp-io-test"
    }
}
