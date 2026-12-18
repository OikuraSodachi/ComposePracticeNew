package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.ConnectResult
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteConnectionState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class FtpSessionManagerCloseTest {

    private val fixture = SessionManagerFixture()
    private val manager = fixture.manager
    private val client = InterceptingFtpClient().also { intercepting -> fixture.clientFactory = { intercepting } }
    private val listArguments = CopyOnWriteArrayList<String>()
    private val cwdArguments = CopyOnWriteArrayList<String>()
    private lateinit var server: ScriptedFtpServer

    @After
    fun tearDown() = fixture.close()

    @Test
    fun `LIST 서버에 연결할 때는 목록을 조회하지 않는다`() {
        val result = connectToListServer { exchange -> sendListing(exchange, "a.txt") }

        assertEquals(ConnectResult.Connected, result)
        assertFalse(server.received.toString(), "LIST" in server.received)
    }

    @Test
    fun `LIST 서버의 목록은 디렉터리로 이동한 뒤 인자 없는 LIST로 조회한다`() {
        connectToListServer { exchange -> sendListing(exchange, "a.txt") }

        assertEquals(setOf("a.txt"), listedNamesOf("ftp://host/r"))
        assertEquals(listOf("/r"), cwdArguments)
        assertEquals("경로 인자도 -a 같은 옵션도 보내지 않는다", listOf(""), listArguments)
    }

    @Test
    fun `로그인 직후 종료 요청으로 연결이 닫히면 연결 성공으로 알리지 않는다`() {
        val closer = AtomicReference<Thread?>()
        client.beforeCommand = { command ->
            if (command == "PWD") {
                closer.set(thread { runBlocking { manager.disconnect() } })
                awaitUntil("제어 연결 소켓이 닫히지") { client.isControlSocketClosed }
            }
        }
        val result = connectToListServer { exchange -> sendListing(exchange, "a.txt") }
        closer.get()?.join(ScriptedFtpServer.TIMEOUT_MILLIS.toLong())

        assertEquals(ConnectResult.Failed(ConnectFailureReason.CONNECTION_FAILED), result)
        assertNull(manager.current())
        assertEquals(RemoteConnectionState.Disconnected, manager.connectionState.value)
        assertFalse(client.isConnected)
    }

    @Test
    fun `서버에 접속하기 전에 종료를 요청해도 연결 성공으로 알리지 않는다`() {
        val closer = AtomicReference<Thread?>()
        client.beforeConnect = {
            val disconnecting = thread { runBlocking { manager.disconnect() } }
            closer.set(disconnecting)
            awaitUntil("종료 요청이 세션 잠금을 기다리지") { disconnecting.state == Thread.State.WAITING || disconnecting.state == Thread.State.TIMED_WAITING }
        }
        val result = connectToListServer { exchange -> sendListing(exchange, "a.txt") }
        closer.get()?.join(ScriptedFtpServer.TIMEOUT_MILLIS.toLong())

        assertEquals(ConnectResult.Failed(ConnectFailureReason.CONNECTION_FAILED), result)
        assertNull(manager.current())
        assertFalse(client.isConnected)
    }

    @Test
    fun `목록을 받는 중 종료를 요청하면 데이터 연결까지 리셋해 명령을 연결 끊김으로 끝낸다`() {
        val dataResetByClient = AtomicBoolean(false)
        val closer = AtomicReference<Thread?>()
        connectToListServer { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Here comes the directory listing")
                socket.getOutputStream().write(listingLines("a.txt").toByteArray())
                closer.set(thread { runBlocking { manager.disconnect() } })
                socket.soTimeout = ScriptedFtpServer.TIMEOUT_MILLIS
                dataResetByClient.set(isResetOnRead(socket))
            }
        }

        val listing = runBlocking { manager.withBrowsingSession { it.listing.listFiles(FtpUri("ftp://host/r")) } }
        closer.get()?.join(ScriptedFtpServer.TIMEOUT_MILLIS.toLong())

        assertTrue(listing.toString(), listing is IoResult.ConnectionLost)
        assertTrue("데이터 연결을 리셋해 전송을 기다리지 않는다", dataResetByClient.get())
        assertFalse("진행 중인 명령이 있으면 다른 스레드에서 QUIT을 보내지 않는다", "QUIT" in server.received)
        assertFalse(client.isConnected)
    }

    @Test
    fun `진행 중인 명령이 없을 때 종료를 요청하면 로그아웃한 뒤 연결을 닫는다`() {
        connectToListServer { exchange -> sendListing(exchange, "a.txt") }

        runBlocking { manager.disconnect() }

        assertEquals("QUIT", server.received.last())
        assertNull(manager.current())
        assertEquals(RemoteConnectionState.Disconnected, manager.connectionState.value)
        assertFalse(client.isConnected)
    }

    @Test
    fun `앱이 연결을 더 유지할 수 없어 끝내면 연결을 닫고 끊김으로 남긴다`() {
        connectToListServer { exchange -> sendListing(exchange, "a.txt") }

        assertTrue(runBlocking { manager.drop() })

        assertEquals(RemoteConnectionState.Lost, manager.connectionState.value)
        assertEquals("QUIT", server.received.last())
        assertFalse(client.isConnected)
    }

    @Test
    fun `연결 작업 중에는 끊김으로 끝내지 않아 그 연결 작업이 연결에 성공한다`() {
        val dropped = AtomicReference<Boolean?>()
        client.beforeConnect = {
            dropped.set(runBlocking { manager.drop() })
        }

        val result = connectToListServer { exchange -> sendListing(exchange, "a.txt") }

        assertEquals(false, dropped.get())
        assertEquals(ConnectResult.Connected, result)
        assertEquals(RemoteConnectionState.Connected("server"), manager.connectionState.value)
    }

    @Test
    fun `연결된 세션이 없으면 끊김으로 끝내지 않는다`() {
        assertFalse(runBlocking { manager.drop() })

        assertEquals(RemoteConnectionState.Disconnected, manager.connectionState.value)
    }

    @Test
    fun `종료가 끝나기 전에는 작업 중으로 보인다`() {
        connectToListServer { exchange -> sendListing(exchange, "a.txt") }
        var connectingWhileQuitting: Boolean? = null
        client.beforeCommand = { command -> if (command == "QUIT") connectingWhileQuitting = manager.isConnecting.value }

        runBlocking { manager.disconnect() }

        assertEquals(true, connectingWhileQuitting)
    }

    @Test
    fun `접속과 종료가 모두 끝나면 작업 중으로 보이지 않는다`() {
        connectToListServer { exchange -> sendListing(exchange, "a.txt") }
        assertFalse(manager.isConnecting.value)

        runBlocking { manager.disconnect() }

        assertFalse(manager.isConnecting.value)
    }

    private fun connectToListServer(onList: (ScriptedFtpServer.Exchange) -> Unit): ConnectResult {
        server = fixture.server(
            mapOf(
                "CWD" to { exchange ->
                    cwdArguments += exchange.argument
                    exchange.send("250 Directory changed")
                },
                "LIST" to { exchange ->
                    listArguments += exchange.argument
                    onList(exchange)
                },
            )
        )
        return fixture.connect(server)
    }

    private fun listedNamesOf(path: String): Set<String> {
        val listing = runBlocking { manager.withBrowsingSession { it.listing.listFiles(FtpUri(path)) } }
        return (listing as IoResult.Success).value.mapTo(HashSet()) { (it as ListedItem.Entry).entry.name }
    }

    private fun sendListing(exchange: ScriptedFtpServer.Exchange, vararg names: String) {
        exchange.data.accept().use { socket ->
            exchange.send("150 Here comes the directory listing")
            socket.getOutputStream().write(listingLines(*names).toByteArray())
        }
        exchange.send("226 Transfer complete")
    }

    private fun listingLines(vararg names: String): String =
        names.joinToString("") { name -> "-rw-r--r--   1 user group        1 Jan 01 00:00 $name\r\n" }

    private fun isResetOnRead(socket: Socket): Boolean = try {
        socket.getInputStream().read()
        false
    } catch (_: SocketException) {
        true
    }

    private class InterceptingFtpClient : SessionFtpClient() {
        @Volatile var beforeCommand: (String) -> Unit = {}
        @Volatile var beforeConnect: () -> Unit = {}
        val isControlSocketClosed: Boolean get() = _socket_?.isClosed ?: true

        override fun sendCommand(command: String, args: String?): Int {
            beforeCommand(command)
            return super.sendCommand(command, args)
        }

        override fun connect(hostname: String, port: Int) {
            beforeConnect()
            super.connect(hostname, port)
        }
    }
}
