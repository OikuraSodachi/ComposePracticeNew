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
import java.nio.file.Files

class FtpDataCommandRefusalTest {

    private val dir: File = Files.createTempDirectory("ftp-data-refusal-test").toFile()
    private val client = SessionFtpClient().apply { defaultTimeout = TIMEOUT_MILLIS }
    private var server: ScriptedFtpServer? = null

    @After
    fun tearDown() {
        runCatching { client.disconnect() }
        server?.close()
        dir.deleteRecursively()
    }

    @Test
    fun `목록 조회의 PASV가 거부되면 LIST가 아니라 PASV 실패로 알리고 세션을 유지한다`() {
        val scripted = ScriptedFtpServer(mapOf("PASV" to { exchange -> exchange.send("500 PASV not understood") })).also { server = it }
        val session = connectedSession(scripted)
        val executor = FtpOperationParts(session, Dispatchers.IO)

        val result = runBlocking { executor.listing.listFiles(FtpUri("ftp://host/r")) }

        assertEquals(IoResult.ItemFailed(FailureReason.ServerRefused(RemoteStep.PREPARE_TRANSFER, "500 PASV not understood")), result)
        assertFalse("준비 명령이 거부되면 LIST를 보내지 않아야 함", "LIST" in scripted.received)
        assertTrue("세션이 유지돼야 함", runBlocking { session.isReady() })
    }

    @Test
    fun `다운로드의 PASV가 거부되면 RETR가 아니라 PASV 실패로 알린다`() {
        val scripted = ScriptedFtpServer(mapOf("PASV" to { exchange -> exchange.send("500 PASV not understood") })).also { server = it }

        val reason = downloadFailureReason(scripted)

        assertEquals(FailureReason.ServerRefused(RemoteStep.PREPARE_TRANSFER, "500 PASV not understood"), reason)
        assertFalse("준비 명령이 거부되면 RETR를 보내지 않아야 함", "RETR" in scripted.received)
    }

    @Test
    fun `다운로드의 RETR가 거부되면 RETR 실패로 알린다`() {
        val scripted = ScriptedFtpServer(mapOf("RETR" to { exchange -> exchange.send("550 No such file") })).also { server = it }

        val reason = downloadFailureReason(scripted)

        assertEquals(FailureReason.ServerRefused(RemoteStep.DOWNLOAD, "550 No such file"), reason)
    }

    private fun downloadFailureReason(scripted: ScriptedFtpServer): FailureReason? {
        val session = connectedSession(scripted)
        val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
        val result = runBlocking {
            downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {}
        }
        assertTrue("세션이 유지돼야 함", runBlocking { session.isReady() })
        return (result as IoResult.PartiallyFailed).failures.single().reason
    }

    private fun connectedSession(scripted: ScriptedFtpServer): FtpSession {
        client.connect(scripted.host, scripted.port)
        client.soTimeout = TIMEOUT_MILLIS
        client.enterLocalPassiveMode()
        return FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }
    }
}
