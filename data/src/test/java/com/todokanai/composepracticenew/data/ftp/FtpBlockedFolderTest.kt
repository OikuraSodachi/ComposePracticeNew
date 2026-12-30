package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.repository.OperationNotices
import com.todokanai.composepracticenew.testviews.asBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpBlockedFolderTest {

    private val dir: File = Files.createTempDirectory("ftp-blocked-folder-test").toFile()

    private val client = FakeFtpClient().apply {
        streamContent = "data".toByteArray()
        features = setOf("MLST")
    }

    private val session = FtpSession(client, Dispatchers.IO).also { runBlocking { it.markLoggedIn(home = null) } }

    private val parts = FtpOperationParts(session, Dispatchers.IO)

    private val reports = mutableListOf<ProgressPhase>()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `다운로드는 만들지 못한 폴더만 실패로 알리고 안쪽은 받지 않는다`() {
        client.mlsdListings = listingsWithUncreatableFolder

        val result = download("r")

        assertEquals(listOf("r/$UNCREATABLE"), failedPathsOf(result))
        assertEquals(listOf("/r/ok.txt"), client.retrieveRequests)
        assertEquals("data", File(dir, "r/ok.txt").readText())
    }

    @Test
    fun `다운로드는 만들지 못한 폴더의 파일만큼 진행률을 넘긴다`() {
        client.mlsdListings = listingsWithUncreatableFolder

        download("r")

        assertLastProgress(writtenBytes = 12, passedOverBytes = 8, fileIndex = 3)
    }

    @Test
    fun `다운로드는 고른 폴더를 만들지 못해도 그 안의 파일만큼 진행률을 넘긴다`() {
        client.mlsdListings = mapOf("/$UNCREATABLE" to listOf("type=file;size=4; a.txt"), "/r" to listOf("type=file;size=4; ok.txt"))

        val result = download(UNCREATABLE, "r")

        assertEquals(listOf(UNCREATABLE), failedPathsOf(result))
        assertEquals(listOf("/r/ok.txt"), client.retrieveRequests)
        assertLastProgress(writtenBytes = 8, passedOverBytes = 4, fileIndex = 2)
    }

    @Test
    fun `업로드는 생성을 거부당한 폴더만 실패로 알리고 안쪽은 올리지 않는다`() {
        val source = sourceWithRefusedFolder()

        val result = upload(source)

        assertEquals(listOf("src/refused"), failedPathsOf(result))
        assertEquals(listOf("/src/z.txt"), client.storeRequests)
        assertEquals(listOf("/src", "/src/refused"), client.makeDirectoryRequests)
    }

    @Test
    fun `업로드는 생성을 거부당한 폴더의 파일만큼 진행률을 넘긴다`() {
        val source = sourceWithRefusedFolder()

        upload(source)

        assertLastProgress(writtenBytes = 12, passedOverBytes = 8, fileIndex = 3)
    }

    @Test
    fun `업로드는 생성을 거부당해도 이미 있는 폴더면 안쪽을 올린다`() {
        val source = sourceWithRefusedFolder()
        client.onChangeWorkingDirectory = { true }

        assertEquals(IoResult.Done, upload(source))

        assertEquals(setOf("/src/refused/a.txt", "/src/refused/inner/b.txt", "/src/z.txt"), client.storeRequests.toSet())
    }

    private val listingsWithUncreatableFolder = mapOf(
        "/r" to listOf("type=dir; $UNCREATABLE", "type=file;size=4; ok.txt"),
        "/r/$UNCREATABLE" to listOf("type=file;size=4; a.txt", "type=dir; inner", "해석할 수 없는 줄"),
        "/r/$UNCREATABLE/inner" to listOf("type=file;size=4; b.txt")
    )

    private fun sourceWithRefusedFolder(): File {
        val source = File(dir, "src")
        File(source, "refused/inner").mkdirs()
        listOf("refused/a.txt", "refused/inner/b.txt", "z.txt").forEach { File(source, it).writeText("data") }
        client.onMakeDirectory = { !it.startsWith("/src/refused") }
        client.onChangeWorkingDirectory = { !it.startsWith("/src/refused") }
        return source
    }

    private fun download(vararg names: String): IoResult<Unit> = runBlocking {
        parts.downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle()).download(
            sources = names.map { DownloadSource(FtpUri("ftp://host/$it"), File(dir, it).path, true) },
            resolveConflict = UnexpectedConflictResolver,
            onProgress = { reports += it }
        )
    }

    private fun upload(source: File): IoResult<Unit> = runBlocking {
        parts.uploader(OperationNotices(), unlimitedThrottle()).upload(listOf(UploadSource(source.path, FtpUri("ftp://host/src")))) { reports += it }
    }

    private fun failedPathsOf(result: IoResult<Unit>): List<String> = (result as IoResult.PartiallyFailed).failures.map { it.path }

    private fun assertLastProgress(writtenBytes: Long, passedOverBytes: Long, fileIndex: Int) {
        val last = reports.last().asBytes()
        assertEquals(writtenBytes, last.writtenBytes)
        assertEquals(passedOverBytes, last.passedOverBytes)
        assertEquals(fileIndex, last.fileIndex)
    }

    private companion object {
        val UNCREATABLE = "x".repeat(300)
    }
}
