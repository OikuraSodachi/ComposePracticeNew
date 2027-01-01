package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.ProgressPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files

class FtpTransferFileProgressTest {

    private val dir: File = Files.createTempDirectory("ftp-file-progress-test").toFile()
    private val client = FakeFtpClient().apply { streamContent = "data".toByteArray() }
    private val session = FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }
    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())
    private val uploader = FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle())
    private val reports = mutableListOf<ProgressPhase>()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `크기를 아는 파일을 받으면 완료 응답 전에는 99까지만 보고하고 완료 응답 뒤에 100%를 보고한다`() {
        client.onMlst = { mlstReply(size = 4) }

        assertEquals(IoResult.Done, download())

        assertEquals(listOf(99, 100), reports.map { it.asKnown().percent })
        assertTrue(reports.all { it.asKnown().totalBytes == 4L && it.asBytes().fileCount == 1 })
    }

    @Test
    fun `0바이트 파일을 받아도 완료 응답 뒤에 100%를 보고한다`() {
        client.streamContent = ByteArray(0)
        client.onMlst = { mlstReply(size = 0) }

        assertEquals(IoResult.Done, download())

        assertEquals(ByteAmount.Known(100, 0), reports.single().asBytes().amount)
    }

    @Test
    fun `크기를 모르는 파일을 받으면 퍼센트 없이 크기를 모르는 파일 하나로 보고하고 끝나면 받은 바이트로 100%를 보고한다`() {
        assertEquals(IoResult.Done, download())

        val inProgress = reports.first()
        inProgress.asPartlyUnknown()
        assertEquals(KnownSizeProgress(knownTotalBytes = 0, knownWrittenBytes = 0, knownCompletedBytes = 0, unknownFileCount = 1, unknownWrittenBytes = 4), inProgress.asPartlyUnknown().knownSize)
        assertEquals(ByteAmount.Known(100, 4), reports.last().asBytes().amount)
    }

    @Test
    fun `0바이트 파일을 올려도 완료 응답 뒤에 100%를 보고한다`() {
        val empty = File(dir, "empty.txt").apply { writeBytes(ByteArray(0)) }

        assertEquals(IoResult.Done, runBlocking { uploader.upload(listOf(UploadSource(empty.path, FtpUri("ftp://host/r/empty.txt"))), onProgress = { reports += it }) })

        assertEquals(ByteAmount.Known(100, 0), reports.single().asBytes().amount)
    }

    @Test
    fun `여러 항목을 올리면 진행률을 묶음 전체로 보고하고 항목마다 처음으로 돌아가지 않는다`() {
        val first = File(dir, "a.txt").apply { writeBytes(ByteArray(3)) }
        val second = File(dir, "b.txt").apply { writeBytes(ByteArray(4)) }

        val result = runBlocking {
            uploader.upload(listOf(UploadSource(first.path, FtpUri("ftp://host/r/a.txt")), UploadSource(second.path, FtpUri("ftp://host/r/b.txt"))), onProgress = { reports += it })
        }

        assertEquals(IoResult.Done, result)
        assertTrue(reports.toString(), reports.all { it.asKnown().totalBytes == 7L && it.asBytes().fileCount == 2 })
        val progresses = reports.map { it.asKnown().percent }
        assertEquals("진행률이 줄어들면 안 됨: $progresses", progresses.sorted(), progresses)
        assertEquals(100, progresses.last())
    }

    @Test
    fun `여러 항목을 올릴 때 앞 파일을 열지 못해도 다음 파일은 자기 순번으로 보고한다`() {
        val missing = File(dir, "missing.txt")
        val second = File(dir, "b.txt").apply { writeBytes(ByteArray(4)) }

        runBlocking {
            uploader.upload(listOf(UploadSource(missing.path, FtpUri("ftp://host/r/missing.txt")), UploadSource(second.path, FtpUri("ftp://host/r/b.txt"))), onProgress = { reports += it })
        }

        val secondReports = reports.filter { it.asBytes().currentFile?.name == "b.txt" }
        assertTrue(reports.toString(), secondReports.isNotEmpty())
        assertTrue(reports.toString(), secondReports.all { it.asBytes().fileIndex == 2 && it.asBytes().fileCount == 2 })
    }

    @Test
    fun `폴더를 올리다 파일 하나가 전송 도중 실패하면 남은 몫만 넘긴다`() {
        val fileBytes = TRANSFER_BUFFER_SIZE * 2
        val folder = File(dir, "folder").apply { mkdir() }
        listOf("a.bin", "b.bin").forEach { File(folder, it).writeBytes(ByteArray(fileBytes)) }
        val stores = ArrayDeque(listOf(FailingOnSecondWrite(), ByteArrayOutputStream()))
        client.storeStreamOf = { stores.removeFirst() }

        val result = runBlocking { uploader.upload(listOf(UploadSource(folder.path, FtpUri("ftp://host/r/folder"))), onProgress = { reports += it }) }

        assertTrue(result.toString(), result is IoResult.PartiallyFailed)
        val last = reports.last().asBytes()
        assertEquals(fileBytes * 2L, last.writtenBytes)
        assertEquals(TRANSFER_BUFFER_SIZE.toLong(), last.passedOverBytes)
        assertEquals(2, last.fileIndex)
    }

    @Test
    fun `올리기를 시작한 뒤 사라진 파일도 시작할 때 센 크기로 넘긴다`() {
        val first = File(dir, "a.txt").apply { writeBytes(ByteArray(3)) }
        val vanished = File(dir, "b.txt").apply { writeBytes(ByteArray(4)) }

        val result = runBlocking {
            uploader.upload(
                listOf(UploadSource(first.path, FtpUri("ftp://host/r/a.txt")), UploadSource(vanished.path, FtpUri("ftp://host/r/b.txt"))),
                onProgress = {
                    vanished.delete()
                    reports += it
                }
            )
        }

        assertTrue(result is IoResult.PartiallyFailed)
        val last = reports.last().asBytes()
        assertEquals(7L, last.writtenBytes)
        assertEquals(4L, last.passedOverBytes)
        assertEquals(2, last.fileIndex)
    }

    @Test
    fun `받을 파일의 자리를 만들지 못해도 그 몫을 넘긴다`() {
        client.onMlst = { mlstReply(size = 4) }
        val sources = listOf("x".repeat(300), "b.txt").map { DownloadSource(FtpUri("ftp://host/r/$it"), File(dir, it).path, false) }

        val result = runBlocking {
            downloader.download(sources = sources, resolveConflict = UnexpectedConflictResolver, onProgress = { if (it !is IndeterminatePhase) reports += it })
        }

        assertTrue(result is IoResult.PartiallyFailed)
        val last = reports.last().asBytes()
        assertEquals(8L, last.writtenBytes)
        assertEquals(4L, last.passedOverBytes)
        assertEquals(2, last.fileIndex)
    }

    @Test
    fun `여러 항목을 받으면 진행률을 묶음 전체로 보고하고 항목마다 처음으로 돌아가지 않는다`() {
        client.onMlst = { mlstReply(size = 4) }
        val sources = listOf("a.txt", "b.txt").map { DownloadSource(FtpUri("ftp://host/r/$it"), File(dir, it).path, false) }

        val result = runBlocking {
            downloader.download(sources = sources, resolveConflict = UnexpectedConflictResolver, onProgress = { if (it !is IndeterminatePhase) reports += it })
        }

        assertEquals(IoResult.Done, result)
        assertTrue(reports.toString(), reports.all { it.asKnown().totalBytes == 8L && it.asBytes().fileCount == 2 })
        val progresses = reports.map { it.asKnown().percent }
        assertEquals("진행률이 줄어들면 안 됨: $progresses", progresses.sorted(), progresses)
        assertEquals(listOf(100), progresses.filter { it == 100 })
        assertEquals(100, progresses.last())
    }

    private class FailingOnSecondWrite : OutputStream() {
        private var writes = 0

        override fun write(b: Int) = throw UnsupportedOperationException()

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (++writes == 2) throw IOException("connection reset")
        }
    }

    private fun mlstReply(size: Long) = listOf("250-Listing a.txt", " type=file;size=$size; a.txt", "250 End")

    private fun download(): IoResult<Unit> = runBlocking {
        downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver, onProgress = { if (it !is IndeterminatePhase) reports += it })
    }
}
