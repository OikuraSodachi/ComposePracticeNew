package com.todokanai.composepracticenew.data.ftp

import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FtpSessionIoTimeoutTest {

    @Test
    fun `상한이 0이면 세션을 만들지 않는다`() {
        assertThrows(IllegalArgumentException::class.java) { FtpSession(SessionFtpClient(), Dispatchers.IO, ioTimeoutMillis = 0) }
    }

    @Test
    fun `상한이 음수면 세션을 만들지 않는다`() {
        assertThrows(IllegalArgumentException::class.java) { FtpSession(SessionFtpClient(), Dispatchers.IO, ioTimeoutMillis = -1) }
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `수동 모드로 바꾸지 않은 채 데이터 연결을 열면 구현 오류로 바로 실패한다`() {
        val client = SessionFtpClient()
        FtpSession(client, Dispatchers.IO, ioTimeoutMillis = ScriptedFtpServer.TIMEOUT_MILLIS)

        ScriptedFtpServer().use { server ->
            client.connect(server.host, server.port)
            try {
                assertThrows(IllegalStateException::class.java) { client.retrieveFileStream("a.bin") }
            } finally {
                runCatching { client.disconnect() }
            }
        }
    }

    private companion object {
        const val TEST_TIMEOUT_MILLIS = 10_000L
    }

    @Test
    fun `세션은 클라이언트에 먼저 정해 둔 소켓 상한을 자기 상한으로 덮어쓴다`() {
        val client = SessionFtpClient().apply { defaultTimeout = 1 }

        FtpSession(client, Dispatchers.IO, ioTimeoutMillis = 5_000)

        assertEquals(5_000, client.defaultTimeout)
    }
}
