package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.RemoteServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.NoRouteToHostException
import java.net.ServerSocket
import java.net.UnknownHostException

class FtpConnectFailureReasonTest {

    private val fixture = SessionManagerFixture()

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `서버가 접속 인사를 보내지 않으면 시간 초과로 알린다`() {
        val server = fixture.server(greeting = { null })

        assertEquals(ConnectResult.Failed(ConnectFailureReason.TimedOut), fixture.connect(server))
    }

    @Test
    fun `아무도 받지 않는 포트에 접속하면 접속할 수 없음으로 알린다`() {
        val server = fixture.server()
        val closedPort = ServerSocket(0).use { it.localPort }

        assertEquals(ConnectResult.Failed(ConnectFailureReason.Unreachable), connect(fixture.remoteServerOf(server).copy(port = closedPort)))
    }

    @Test
    fun `호스트를 찾지 못하면 호스트 없음으로 알린다`() {
        assertEquals(ConnectResult.Failed(ConnectFailureReason.HostNotFound), connectFailingWith(UnknownHostException("nowhere")))
    }

    @Test
    fun `호스트로 가는 경로가 없으면 접속할 수 없음으로 알린다`() {
        assertEquals(ConnectResult.Failed(ConnectFailureReason.Unreachable), connectFailingWith(NoRouteToHostException("Host unreachable")))
    }

    @Test
    fun `나눌 수 없는 입출력 실패는 연결 실패로 알린다`() {
        assertEquals(ConnectResult.Failed(ConnectFailureReason.ConnectionFailed), connectFailingWith(IOException("broken")))
    }

    private fun connectFailingWith(cause: IOException): ConnectResult {
        fixture.clientFactory = { FailingConnectClient(cause) }
        return connect(fixture.remoteServerOf(fixture.server()))
    }

    private fun connect(target: RemoteServer): ConnectResult =
        runBlocking { fixture.manager.connect(target) }

    private class FailingConnectClient(private val cause: IOException) : SessionFtpClient() {
        override fun connect(hostname: String, port: Int) {
            throw cause
        }
    }
}
