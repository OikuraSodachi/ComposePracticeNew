package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.ftp.ScriptedFtpServer.Companion.TIMEOUT_MILLIS
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class FtpListingStalledDataTest {

    private val client = SessionFtpClient()
    private val session = FtpSession(client, Dispatchers.IO, ioTimeoutMillis = IO_TIMEOUT_MILLIS)
    private var server: ScriptedFtpServer? = null

    @After
    fun tearDown() {
        runCatching { client.disconnect() }
        server?.close()
    }

    @Test(timeout = TEST_TIMEOUT_MILLIS)
    fun `목록 데이터가 오지 않으면 그 폴더만 실패하고 세션은 다음 조회를 그대로 처리한다`() {
        val listCount = AtomicInteger()
        val serverEnd = AtomicReference<DataEnd>()
        connect { exchange ->
            val stall = listCount.getAndIncrement() == 0
            exchange.data.accept().use { socket ->
                exchange.send("150 Here comes the directory listing")
                if (stall) serverEnd.set(readToEnd(socket))
                else socket.getOutputStream().write("-rw-r--r--   1 user group        1 Jan 01 00:00 a.txt\r\n".toByteArray())
            }
            exchange.send(if (stall) "426 Transfer aborted" else "226 Transfer complete")
        }
        val commands = FtpBrowsingParts(session, Dispatchers.IO)

        val stalled = runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) }
        val next = runBlocking { commands.listing.listFiles(FtpUri("ftp://host/r")) }

        assertEquals(IoResult.ItemFailed(FailureReason.RemoteStepFailed(RemoteStep.LIST_FOLDER, FailureReason.TransferFailed("Read timed out", "426 Transfer aborted"))), stalled)
        assertEquals(DataEnd.RESET, serverEnd.get())
        assertTrue(runBlocking { session.isReady() })
        assertEquals(listOf("ftp://host/r/a.txt"), (next as IoResult.Success).value.map { (it as ListedItem.Entry).entry.path })
    }

    private fun readToEnd(socket: Socket): DataEnd = try {
        val input = socket.getInputStream()
        while (input.read() != -1) Unit
        DataEnd.EOF
    } catch (_: SocketException) {
        DataEnd.RESET
    }

    private enum class DataEnd {
        EOF,
        RESET
    }

    private fun connect(onList: (ScriptedFtpServer.Exchange) -> Unit) {
        val scripted = ScriptedFtpServer(mapOf("LIST" to onList)).also { server = it }
        client.connect(scripted.host, scripted.port)
        client.soTimeout = TIMEOUT_MILLIS
        client.enterLocalPassiveMode()
        runBlocking { session.markLoggedIn(home = null) }
    }

    private companion object {
        const val IO_TIMEOUT_MILLIS = 300
        const val TEST_TIMEOUT_MILLIS = 15_000L
    }
}
