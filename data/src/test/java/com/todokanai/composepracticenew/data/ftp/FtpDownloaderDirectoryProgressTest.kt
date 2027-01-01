package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpDownloaderDirectoryProgressTest {

    private val dir: File = Files.createTempDirectory("ftp-directory-progress-test").toFile()
    private val client = FakeFtpClient().apply {
        streamContent = "data".toByteArray()
        features = setOf("MLST")
    }
    private val session = FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }
    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
    private val reports = mutableListOf<ProgressPhase>()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `크기를 모르는 파일이 있으면 마칠 때까지 진행률 없이 보고하고 끝나면 100%다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=4; known.txt", "type=file; unknown.bin"))

        assertEquals(IoResult.Done, download())

        val inProgress = reports.dropLast(1)
        assertTrue(inProgress.isNotEmpty())
        inProgress.forEach { it.asPartlyUnknown() }
        assertEquals(KnownSizeProgress(knownTotalBytes = 4, knownWrittenBytes = 4, knownCompletedBytes = 0, unknownFileCount = 1, unknownWrittenBytes = 0), inProgress.first().asPartlyUnknown().knownSize)
        assertEquals(ByteAmount.Known(100, 8), reports.last().asBytes().amount)
    }

    @Test
    fun `받기 전 트리를 수집하는 동안 준비 단계를 알린다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=4; a.txt"))
        val all = mutableListOf<ProgressPhase>()

        runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), resolveConflict = UnexpectedConflictResolver, onProgress = { all += it }) }

        assertEquals(IndeterminatePhase.Preparing(1, "a.txt"), all.first())
        assertTrue(all.drop(1).all { it is ProgressPhase.Bytes })
    }

    @Test
    fun `모든 파일의 크기를 알면 합계에 대한 퍼센트로 보고하고 100%는 모든 파일을 받은 뒤에 보고한다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=4; a.txt", "type=file;size=4; b.txt"))

        assertEquals(IoResult.Done, download())

        assertEquals(listOf(50, 99, 100), reports.map { it.asKnown().percent })
        assertTrue(reports.all { it.asKnown().totalBytes == 8L })
    }

    @Test
    fun `앞선 파일이 실패하면 마지막 파일의 완료 응답을 받아도 100%를 보고하지 않는다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=4; a.txt", "type=file;size=4; b.txt"))
        client.onCompletePending = { client.completePendingCalls != 1 }

        assertTrue(download() is IoResult.PartiallyFailed)

        assertTrue(reports.none { it.asKnown().percent == 100 })
    }

    @Test
    fun `파일 자리를 만들지 못해도 그 몫을 넘겨 마지막 파일까지 센다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=4; $TOO_LONG_NAME", "type=file;size=4; b.txt", "type=file;size=4; c.txt"))

        assertTrue(download() is IoResult.PartiallyFailed)

        val last = reports.last().asBytes()
        assertEquals(12L, last.writtenBytes)
        assertEquals(4L, last.passedOverBytes)
        assertEquals(3, last.fileIndex)
    }

    @Test
    fun `받다가 실패한 파일은 이미 센 바이트를 다시 세지 않는다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=10; a.txt", "type=file;size=4; b.txt"))
        client.onCompletePending = { client.completePendingCalls != 1 }

        assertTrue(download() is IoResult.PartiallyFailed)

        val last = reports.last().asBytes()
        assertEquals(14L, last.writtenBytes)
        assertEquals(6L, last.passedOverBytes)
        assertEquals(2, last.fileIndex)
    }

    @Test
    fun `크기를 모르는 파일이 섞이면 실패한 파일의 몫을 크기를 아는 부분의 끝난 몫으로 센다`() {
        client.mlsdListings = mapOf("/r" to listOf("type=file;size=4; $TOO_LONG_NAME", "type=file;size=4; b.txt", "type=file; unknown.bin"))

        assertTrue(download() is IoResult.PartiallyFailed)

        val completedKnown = reports.map { it.asPartlyUnknown().knownSize.knownCompletedBytes }
        assertEquals(8L, completedKnown.last())
        assertEquals(0L, reports.first { it.asBytes().fileIndex == 2 }.asPartlyUnknown().knownSize.unknownWrittenBytes)
    }

    private fun download(): IoResult<Unit> = runBlocking {
        downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), File(dir, "r").path, true)), resolveConflict = UnexpectedConflictResolver, onProgress = { if (it !is IndeterminatePhase) reports += it })
    }

    private companion object {
        val TOO_LONG_NAME = "x".repeat(300)
    }
}
