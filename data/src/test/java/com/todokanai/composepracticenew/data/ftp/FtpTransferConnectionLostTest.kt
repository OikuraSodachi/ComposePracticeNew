package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.apache.commons.net.ftp.FTPConnectionClosedException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpTransferConnectionLostTest {

    private val dir: File = Files.createTempDirectory("ftp-connection-lost-test").toFile()
    private val client = FakeFtpClient().apply { streamContent = "data".toByteArray() }
    private val session = FtpSession(client, Dispatchers.IO)
    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
    private val uploader = FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle())

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `다운로드 완료 확인 중 연결이 끊기면 연결 끊김으로 알리고 세션을 끊김 상태로 바꾼다`() {
        loggedIn()
        client.onCompletePending = { throw FTPConnectionClosedException("Connection closed without indication.") }

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {} }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertFalse(runBlocking { session.isReady() })
    }

    @Test
    fun `업로드 완료 확인 중 서버가 421로 닫으면 연결 끊김으로 알린다`() {
        loggedIn()
        client.onCompletePending = { throw FTPConnectionClosedException("FTP response 421 received.  Server closed connection.") }
        val local = File(dir, "a.txt").apply { writeText("A") }

        val result = runBlocking { uploader.upload(listOf(UploadSource(local.path, FtpUri("ftp://host/r/a.txt")))) {}.singleItemResult() }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertFalse(runBlocking { session.isReady() })
    }

    @Test
    fun `폴더 다운로드 중 완료 확인에서 연결이 끊기면 남은 파일을 시도하지 않고 중단한다`() {
        loggedIn()
        client.remoteFiles = listOf("a.txt", "b.txt")
        client.onCompletePending = { throw FTPConnectionClosedException("Connection closed without indication.") }

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), resolveConflict = UnexpectedConflictResolver) {} }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertEquals(listOf("/r/a.txt"), client.retrieveRequests)
    }

    @Test
    fun `여러 항목을 올리다 연결이 끊기면 남은 항목을 시도하지 않는다`() {
        loggedIn()
        client.onCompletePending = { throw FTPConnectionClosedException("Connection closed without indication.") }
        val first = File(dir, "a.txt").apply { writeText("A") }
        val second = File(dir, "b.txt").apply { writeText("B") }
        var sessionUses = 0
        val counting = object : FtpCommandSession {
            override suspend fun <T> withConnectedClient(block: suspend (FtpCommandClient) -> IoResult.SingleResult<T>): IoResult.SingleResult<T> {
                sessionUses++
                return session.withConnectedClient(block)
            }
        }
        val dataCommands = DataCommandRunner(session)
        val observed = FtpUploader(counting, dataCommands, OperationNotices(), unlimitedThrottle(), Dispatchers.IO)

        val result = runBlocking { observed.upload(listOf(UploadSource(first.path, FtpUri("ftp://host/r/a.txt")), UploadSource(second.path, FtpUri("ftp://host/r/b.txt")))) {} }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertEquals("남은 항목은 세션을 쓰지 않아야 함", 1, sessionUses)
    }

    @Test
    fun `크기 조회 중 연결이 끊기면 크기 미확인으로 넘기지 않고 연결 끊김으로 알린다`() {
        loggedIn()
        client.onMlst = { throw FTPConnectionClosedException("Connection closed without indication.") }

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {} }

        assertTrue("$result", result is IoResult.ConnectionLost)
        assertTrue("전송을 시작하지 않아야 함", client.retrieveRequests.isEmpty())
        assertFalse(runBlocking { session.isReady() })
    }

    @Test
    fun `완료 확인이 연결 끊김 없이 실패하면 그 항목만 실패로 알리고 세션을 유지한다`() {
        loggedIn()
        client.onCompletePending = { false }

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertTrue("$result", (result as IoResult.ItemFailed).reason is FailureReason.TransferUnconfirmed)
        assertTrue(runBlocking { session.isReady() })
    }

    private fun loggedIn() = runBlocking { session.markLoggedIn(home = null) }
}
