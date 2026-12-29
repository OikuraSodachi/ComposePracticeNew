package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.assumeSymlink
import com.todokanai.composepracticenew.datasource.localTreeBottomUp
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.repository.OperationNotices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpUploaderSymlinkUploadTest {

    private val dir: File = Files.createTempDirectory("ftp-symlink-upload-test").toFile()

    private val source = File(dir, "src").apply { mkdirs(); File(this, "a.txt").writeText("A") }

    private val client = FakeFtpClient()

    private val session = FtpSession(client, Dispatchers.IO)

    private val uploader = FtpOperationParts(session, Dispatchers.IO).uploader(OperationNotices(), unlimitedThrottle())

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
    fun `올릴 항목 자신이 링크면 STOR를 보내지 않고 실패한다`() {
        val link = File(dir, "link")
        assumeSymlink(link, File(source, "a.txt").absoluteFile)

        val result = runBlocking { uploader.upload(listOf(UploadSource(link.path, FtpUri("ftp://host/r/link")))) {}.singleItemResult() }

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink()), result)
        assertEquals(emptyList<String>(), client.storeRequests)
    }

    @Test
    fun `폴더 안의 순환 링크는 따라가지 않고 나머지만 올린 뒤 실패로 알린다`() {
        assumeSymlink(File(source, "loop"), source)

        val result = runBlocking { uploader.upload(listOf(UploadSource(source.path, FtpUri("ftp://host/r")))) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("${source.name}/loop", FailureReason.UnsupportedLink()))), result)
        assertEquals(listOf("/r/a.txt"), client.storeRequests)
    }
}
