package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.SocketTimeoutException
import java.nio.file.Files

class FtpDownloaderInterruptedTransferTest {

    private val dir: File = Files.createTempDirectory("ftp-interrupted-transfer-test").toFile()
    private val client = FakeFtpClient().apply { streamContent = "data".toByteArray() }
    private val session = FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }
    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
    private val localFile = File(dir, "a.txt")

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `전송 중 구현 오류는 전파하고 완료 응답을 기다리지 않으며 세션을 한 번만 종료한다`() {
        client.streamReadFailure = IllegalStateException("구현 오류")

        assertThrows(IllegalStateException::class.java) { runBlocking { download() } }

        assertEquals(0, client.completePendingCalls)
        assertFalse(runBlocking { session.isReady() })
        assertEquals(1, client.disconnectCalls)
    }

    @Test
    fun `전송 중 취소되면 받다 만 파일을 지우고 완료 응답을 읽어 세션을 유지한다`() {
        client.streamReadFailure = CancellationException("취소")

        assertThrows(CancellationException::class.java) { runBlocking { download() } }

        assertFalse("받다 만 파일은 지워야 함", localFile.exists())
        assertEquals(1, client.completePendingCalls)
        assertTrue(runBlocking { session.isReady() })
        assertEquals(0, client.disconnectCalls)
    }

    @Test
    fun `전송 중 취소된 뒤 완료 응답을 읽지 못하면 응답 순서를 잃었으므로 세션을 종료한다`() {
        client.streamReadFailure = CancellationException("취소")
        client.onCompletePending = { throw SocketTimeoutException("Read timed out") }

        assertThrows(CancellationException::class.java) { runBlocking { download() } }

        assertFalse(runBlocking { session.isReady() })
        assertEquals(1, client.disconnectCalls)
    }

    private suspend fun download() = downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), localFile.path, false)), resolveConflict = UnexpectedConflictResolver) {}
}
