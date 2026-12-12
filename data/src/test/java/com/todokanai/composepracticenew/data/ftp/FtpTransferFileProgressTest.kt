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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 단일 파일 다운로드·업로드가 파일 하나짜리 작업으로 폴더 전송과 같은 진행률 규칙을 따르고(#242), 여러 항목 업로드가 묶음 전체로 보고하는지(#356) 검증하는 단위 테스트. */
class FtpTransferFileProgressTest {

    /** 받을 파일과 올릴 파일을 둘 로컬 임시 디렉터리. */
    private val dir: File = Files.createTempDirectory("ftp-file-progress-test").toFile()
    /** 데이터 스트림을 주고받는 가짜 클라이언트. */
    private val client = FakeFtpClient().apply { streamContent = "data".toByteArray() }
    private val session = FtpSession(client).also { runBlocking { it.markLoggedIn(home = null) } }
    private val downloader = FtpOperationParts(session).downloader(UnexpectedLeftoverDiscarder)
    private val uploader = FtpOperationParts(session).uploader(OperationNotices())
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
        // 항목마다 따로 계산하면 진행 막대가 항목 수만큼 0→100%를 반복한다(#356)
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
        // 열지 못한 파일을 세지 않으면 다음 파일부터 순번이 하나씩 밀린다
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

    /** [size] 바이트 파일을 알리는 MLST 응답 줄을 만든다. */
    private fun mlstReply(size: Long) = listOf("250-Listing a.txt", " type=file;size=$size; a.txt", "250 End")

    /** 원격 파일 하나를 받는다. */
    private fun download(): IoResult<Unit> = runBlocking {
        // 받기 전 준비 단계(#284)는 빼고 전송 단계의 진행만 본다
        downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), File(dir, "a.txt").path, false)), resolveConflict = UnexpectedConflictResolver, onProgress = { if (it !is IndeterminatePhase) reports += it })
    }
}
