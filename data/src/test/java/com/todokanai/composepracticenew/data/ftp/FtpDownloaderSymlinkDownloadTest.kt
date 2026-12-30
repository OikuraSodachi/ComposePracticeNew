package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.UnexpectedLeftoverDiscarder
import com.todokanai.composepracticenew.datasource.UnexpectedConflictResolver
import com.todokanai.composepracticenew.datasource.assumeSymlink
import com.todokanai.composepracticenew.datasource.localTreeBottomUp
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpDownloaderSymlinkDownloadTest {

    private val dir: File = Files.createTempDirectory("ftp-symlink-download-test").toFile()

    private val outsideFile = File(dir, "keep.txt").apply { writeText("K") }

    private val client = FakeFtpClient()

    private val session = FtpSession(client, Dispatchers.IO)

    private val downloader = FtpOperationParts(session, Dispatchers.IO).downloader(UnexpectedLeftoverDiscarder, unlimitedThrottle())

    @Before
    fun setUp() {
        runBlocking { session.markLoggedIn(home = null) }
        client.streamContent = byteArrayOf(1)
    }

    @After
    fun tearDown() {
        dir.localTreeBottomUp().forEach { it.file.delete() }
    }

    @Test
    fun `받을 자리가 링크면 RETR를 보내지 않고 링크가 가리키는 파일을 비우지 않는다`() {
        val link = File(dir, "a.txt")
        assumeSymlink(link, outsideFile.absoluteFile)

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r/a.txt"), link.path, false)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink()), result)
        assertEquals(emptyList<String>(), client.retrieveRequests)
        assertEquals("K", outsideFile.readText())
        assertTrue(Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun `폴더 다운로드는 안쪽 자리의 링크만 건너뛰고 나머지를 받은 뒤 실패로 알린다`() {
        client.remoteFiles = listOf("a.txt", "b.txt")
        val localRoot = File(dir, "r").apply { mkdirs() }
        assumeSymlink(File(localRoot, "a.txt"), outsideFile.absoluteFile)

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), localRoot.path, true)), resolveConflict = ProceedingConflictResolver) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("r/a.txt", FailureReason.UnsupportedLink()))), result)
        assertEquals(listOf("/r/b.txt"), client.retrieveRequests)
        assertEquals("K", outsideFile.readText())
    }

    @Test
    fun `받을 폴더 자리가 링크면 묻지 않고 그 안을 받지 않는다`() {
        client.remoteFiles = listOf("a.txt")
        val outside = File(dir, "outside").apply { mkdirs(); File(this, "keep.txt").writeText("K") }
        val localRoot = File(dir, "r")
        assumeSymlink(localRoot, outside.absoluteFile)

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), localRoot.path, true)), resolveConflict = UnexpectedConflictResolver) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink()), result)
        assertEquals(emptyList<String>(), client.retrieveRequests)
        assertEquals(listOf("keep.txt"), outside.list()!!.toList())
    }

    @Test
    fun `하위 폴더 자리가 링크면 링크만 실패로 알리고 그 안을 받지 않는다`() {
        client.features = setOf("MLST")
        client.mlsdListings = mapOf(
            "/r" to listOf("type=dir; sub", "type=file;size=1; b.txt"),
            "/r/sub" to listOf("type=file;size=1; a.txt", "type=dir; inner"),
            "/r/sub/inner" to listOf("type=file;size=1; c.txt")
        )
        val outside = File(dir, "outside").apply { mkdirs(); File(this, "keep.txt").writeText("K") }
        val localRoot = File(dir, "r").apply { mkdirs() }
        assumeSymlink(File(localRoot, "sub"), outside.absoluteFile)

        val result = runBlocking { downloader.download(sources = listOf(DownloadSource(FtpUri("ftp://host/r"), localRoot.path, true)), resolveConflict = ProceedingConflictResolver) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("r/sub", FailureReason.UnsupportedLink()))), result)
        assertEquals(listOf("/r/b.txt"), client.retrieveRequests)
        assertEquals(listOf("keep.txt"), outside.list()!!.toList())
    }

    private val ProceedingConflictResolver = WriteConflictResolver { ConflictChoice.PROCEED }
}
