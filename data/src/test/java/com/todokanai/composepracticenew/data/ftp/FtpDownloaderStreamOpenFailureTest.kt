package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpDownloaderStreamOpenFailureTest {

    private val dir: File = Files.createTempDirectory("ftp-transfer-test").toFile()
    private val client = FakeFtpClient()
    private val session = FtpSession(client, Dispatchers.IO)
    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `폴더 다운로드에서 모든 파일의 스트림을 열지 못해도 완료 확인 없이 모든 파일을 시도한 뒤 실패를 모아 알린다`() {
        runBlocking { session.markLoggedIn(home = null) }
        client.remoteFiles = listOf("a.txt", "b.txt")

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), resolveConflict = UnexpectedConflictResolver) {} }

        assertEquals(listOf("r/a.txt", "r/b.txt"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertEquals(listOf("/r/a.txt", "/r/b.txt"), client.retrieveRequests)
        assertEquals(0, client.completePendingCalls)
        assertTrue("5xx는 연결 끊김이 아니므로 세션이 유지돼야 함", runBlocking { session.isReady() })
    }
}
