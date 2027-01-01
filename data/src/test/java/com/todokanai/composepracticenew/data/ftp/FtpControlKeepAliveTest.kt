package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

class FtpControlKeepAliveTest {

    private val fixture = SessionManagerFixture()
    private val keptAlivePorts = CopyOnWriteArrayList<Int>()

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `탐색 세션과 작업 세션은 각자 제어 연결에 keepalive를 건다`() {
        fixture.enableKeepAlive = ::record
        val server = fixture.server()

        assertEquals(ConnectResult.Connected, fixture.connect(server))
        val token = checkNotNull(fixture.manager.current())
        val result = runBlocking { fixture.operationSessions.withOperationSession(token) { IoResult.Done } }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(server.port, server.port), keptAlivePorts)
    }

    @Test
    fun `데이터 연결에는 keepalive를 걸지 않는다`() {
        val server = fixture.server(mapOf("LIST" to { exchange ->
            exchange.data.accept().close()
            exchange.send("150 Opening")
            exchange.send("226 Done")
        }))
        val session = FtpSession(SessionFtpClient(), Dispatchers.IO, ScriptedFtpServer.TIMEOUT_MILLIS, ::record)

        runBlocking {
            assertEquals(SessionOpening.Opened, session.open(FtpEndpoint(server.host, server.port, "user", "password", "UTF-8")))
            session.withConnectedClient { client ->
                checkNotNull(client.openListStream()).close()
                client.completePendingCommand()
                IoResult.Done
            }
            session.close()
        }

        assertEquals(1, server.received.count { it == "LIST" })
        assertEquals(listOf(server.port), keptAlivePorts)
    }

    @Test
    fun `keepalive를 걸지 못하면 연결 실패로 알리고 연결을 남기지 않는다`() {
        fixture.enableKeepAlive = { throw IOException("setsockopt failed") }

        assertEquals(ConnectResult.Failed(ConnectFailureReason.ConnectionFailed), fixture.connect(fixture.server()))

        assertNull(fixture.manager.current())
        assertFalse(fixture.clients.single().isConnected)
    }

    private fun record(socket: Socket) {
        keptAlivePorts += socket.port
    }
}
