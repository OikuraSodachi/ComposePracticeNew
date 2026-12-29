package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.ftp.ScriptedFtpServer.Companion.TIMEOUT_MILLIS
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class FtpListingRealClientTest {

    private val client = SessionFtpClient().apply { defaultTimeout = TIMEOUT_MILLIS }
    private var server: ScriptedFtpServer? = null

    @After
    fun tearDown() {
        runCatching { client.disconnect() }
        server?.close()
    }

    @Test
    fun `데이터 연결을 열기 전에 받은 450은 빈 목록이 아닌 실패다`() {
        val result = listWith { exchange ->
            exchange.data.accept().close()
            exchange.send("450 No files found")
        }

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.LIST_FOLDER, "450 No files found")), result)
    }

    @Test
    fun `150으로 목록을 보내기 시작한 뒤 받은 450은 받은 항목이 있어도 실패다`() {
        val result = listWith { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Here comes the directory listing")
                socket.getOutputStream().write("-rw-r--r--   1 user group        1 Jan 01 00:00 a.txt\r\n".toByteArray())
            }
            exchange.send("450 Transfer aborted")
        }

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.LIST_FOLDER, "450 Transfer aborted")), result)
    }

    @Test
    fun `150으로 목록을 보내고 226으로 끝나면 받은 항목이 목록이다`() {
        val result = listWith { exchange ->
            exchange.data.accept().use { socket ->
                exchange.send("150 Here comes the directory listing")
                socket.getOutputStream().write("-rw-r--r--   1 user group        1 Jan 01 00:00 a.txt\r\n".toByteArray())
            }
            exchange.send("226 Transfer complete")
        }

        assertEquals(listOf("ftp://host/r/a.txt"), (result as IoResult.Success).value.map { (it as ListedItem.Entry).entry.path })
    }

    @Test
    fun `MLSD가 데이터 연결을 열기 전에 거부되면 그 거부 응답으로 실패한다`() {
        val result = listWith(
            "FEAT" to {
                it.send("211-Features:")
                it.send(" MLST type*;size*;modify*;")
                it.send("211 End")
            },
            "MLSD" to { exchange ->
                exchange.data.accept().close()
                exchange.send("550 No such directory")
            },
        )

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.LIST_FOLDER, "550 No such directory")), result)
    }

    private fun listWith(onList: (ScriptedFtpServer.Exchange) -> Unit): IoResult<List<ListedItem>> = listWith("LIST" to onList)

    private fun listWith(vararg script: Pair<String, (ScriptedFtpServer.Exchange) -> Unit>): IoResult<List<ListedItem>> {
        val scripted = ScriptedFtpServer(mapOf(*script)).also { server = it }
        client.connect(scripted.host, scripted.port)
        client.soTimeout = TIMEOUT_MILLIS
        client.enterLocalPassiveMode()
        val session = FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }
        return runBlocking { FtpBrowsingParts(session, Dispatchers.IO).listing.listFiles(FtpUri("ftp://host/r")) }
    }
}
