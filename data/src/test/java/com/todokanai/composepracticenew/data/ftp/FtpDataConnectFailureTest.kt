package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.data.ftp.ScriptedFtpServer.Companion.TIMEOUT_MILLIS
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files

class FtpDataConnectFailureTest {

    private val dir: File = Files.createTempDirectory("ftp-data-connect-test").toFile()
    private val client = SessionFtpClient().apply { defaultTimeout = TIMEOUT_MILLIS }
    private var server: ScriptedFtpServer? = null

    @After
    fun tearDown() {
        runCatching { client.disconnect() }
        server?.close()
        dir.deleteRecursively()
    }

    @Test
    fun `목록 조회의 데이터 소켓을 연결하지 못하면 그 조회만 실패하고 세션은 다음 조회에 쓸 수 있다`() {
        val refusedPort = unusedPort()
        var pasvCount = 0
        val scripted = ScriptedFtpServer(
            mapOf(
                "PASV" to { exchange ->
                    val port = if (pasvCount++ == 0) refusedPort else exchange.data.localPort
                    exchange.send("227 Entering Passive Mode (127,0,0,1,${port / 256},${port % 256})")
                },
                "LIST" to { exchange ->
                    exchange.data.accept().use { socket ->
                        exchange.send("150 Here comes the directory listing")
                        socket.getOutputStream().write("-rw-r--r--   1 user group        1 Jan 01 00:00 a.txt\r\n".toByteArray())
                    }
                    exchange.send("226 Transfer complete")
                }
            )
        ).also { server = it }
        val session = connectedSession(scripted)
        val executor = FtpOperationParts(session, Dispatchers.IO)

        val failed = runBlocking { executor.listing.listFiles(FtpUri("ftp://host/r")) }

        assertTrue("데이터 연결 실패로 알려야 함: $failed", ((failed as IoResult.ItemFailed).reason).let { it is FailureReason.RemoteStepFailed && it.step == RemoteStep.LIST_FOLDER && it.cause is FailureReason.DataConnectionFailed })
        assertFalse("데이터 소켓을 연결하지 못했으면 LIST를 보내지 않아야 함", "LIST" in scripted.received)
        assertTrue("세션이 유지돼야 함", runBlocking { session.isReady() })

        val listed = runBlocking { executor.listing.listFiles(FtpUri("ftp://host/r")) }

        assertEquals(listOf("ftp://host/r/a.txt"), (listed as IoResult.Success).value.map { (it as ListedItem.Entry).entry.path })
    }

    @Test
    fun `다운로드의 데이터 소켓을 연결하지 못하면 그 파일만 실패하고 만든 빈 파일을 지운다`() {
        val refusedPort = unusedPort()
        val scripted = ScriptedFtpServer(
            mapOf("PASV" to { exchange -> exchange.send("227 Entering Passive Mode (127,0,0,1,${refusedPort / 256},${refusedPort % 256})") })
        ).also { server = it }
        val session = connectedSession(scripted)
        val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
        val localFile = File(dir, "a.txt")

        val result = runBlocking {
            downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), localFile.path, false)), resolveConflict = UnexpectedConflictResolver) {}
        }

        val failure = (result as IoResult.PartiallyFailed).failures.single()
        assertTrue("데이터 연결 실패로 알려야 함: $result", failure.reason is FailureReason.DataConnectionFailed)
        assertFalse("데이터 소켓을 연결하지 못했으면 RETR를 보내지 않아야 함", "RETR" in scripted.received)
        assertFalse("받기 시작하지 못한 다운로드의 빈 파일은 지워야 함", localFile.exists())
        assertTrue("세션이 유지돼야 함", runBlocking { session.isReady() })
    }

    @Test
    fun `데이터 소켓을 연결하지 못했을 때 세션이 이미 끝났으면 이 명령만의 실패가 아니라 예외로 전파한다`() {
        val cause = IOException("Socket closed")
        val runner = DataCommandRunner(EndedSession(cause))

        val thrown = runCatching { runBlocking { runner.run(FakeFtpClient(), DataStreamRequest.List) {} } }.exceptionOrNull()

        assertEquals(cause, thrown)
    }

    @Test
    fun `데이터 소켓을 연결한 뒤 명령의 응답을 읽지 못하면 세션을 끝내고 연결 끊김으로 알린다`() {
        val scripted = ScriptedFtpServer(
            mapOf("RETR" to { exchange ->
                exchange.data.accept()
                exchange.hangUp()
            })
        ).also { server = it }
        val session = connectedSession(scripted)
        val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())

        val result = runBlocking {
            downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {}
        }

        assertTrue("연결 끊김으로 알려야 함: $result", result is IoResult.ConnectionLost)
        assertFalse(runBlocking { session.isReady() })
    }

    private fun connectedSession(scripted: ScriptedFtpServer): FtpSession {
        client.connect(scripted.host, scripted.port)
        client.soTimeout = TIMEOUT_MILLIS
        client.enterLocalPassiveMode()
        return FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }
    }

    private fun unusedPort(): Int = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }

    private class EndedSession(private val cause: IOException) : FtpDataCommandSession {
        override fun <S : java.io.Closeable> openDataConnection(open: () -> S?): DataConnectionOpening<S> = DataConnectionOpening.NotConnected(cause)
        override suspend fun endUnusableSession() {}
        override suspend fun isReady(): Boolean = false
    }
}
