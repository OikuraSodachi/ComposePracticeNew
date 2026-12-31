package com.todokanai.composepracticenew.data.ftp

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException

class DataCommandRunnerTest {

    private val client = FakeFtpClient()

    @Test
    fun `데이터 실패 뒤 서버가 완료로 응답하면 서버의 거부 응답은 없다`() = runBlocking {
        val outcome = DataCommandRunner(OpenedSession(ByteArrayInputStream(ByteArray(0)))).run(client, DataStreamRequest.Retrieve("/a.bin")) { throw IOException("data") }

        assertEquals(null, (outcome as DataCommandOutcome.DataFailed).refusal)
    }

    @Test
    fun `정상으로 닫다 실패하면 이 명령만의 데이터 연결 실패다`() = runBlocking {
        val stream = object : OutputStream() {
            override fun write(b: Int) {}
            override fun close() = throw IOException("flush")
        }

        val outcome = DataCommandRunner(OpenedSession(stream)).run(client, DataStreamRequest.Store("/a.bin")) {}

        assertEquals("flush", (outcome as DataCommandOutcome.DataFailed).cause.message)
        assertEquals(1, client.completePendingCalls)
    }

    @Test
    fun `데이터 실패 뒤 완료 응답도 읽지 못하면 완료 응답 실패를 던지고 데이터 실패를 붙인다`() {
        val timeout = SocketTimeoutException("Read timed out")
        client.onCompletePending = { throw timeout }

        val thrown = assertThrows(SocketTimeoutException::class.java) {
            runBlocking { DataCommandRunner(OpenedSession(ByteArrayInputStream(ByteArray(0)))).run(client, DataStreamRequest.Retrieve("/a.bin")) { throw IOException("data") } }
        }

        assertEquals(timeout, thrown)
        assertEquals("data", thrown.suppressed.single().message)
    }

    @Test
    fun `주고받기를 마치면 스트림을 닫는다`() = runBlocking {
        var closed = false
        val stream = object : InputStream() {
            override fun read(): Int = -1
            override fun close() { closed = true }
        }

        val outcome = DataCommandRunner(OpenedSession(stream)).run(client, DataStreamRequest.Retrieve("/a.bin")) { it.readBytes() }

        assertEquals(DataCommandOutcome.Finished(true), outcome)
        assertTrue(closed)
    }

    private class OpenedSession(private val stream: Closeable) : FtpDataCommandSession {
        @Suppress("UNCHECKED_CAST")
        override fun <S : Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S> = DataConnectionOpening.Opened(DataConnection(stream as S, emptyList()))
        override suspend fun endUnusableSession() {}
        override suspend fun isReady(): Boolean = true
    }
}
