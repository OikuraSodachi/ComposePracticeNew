package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.datasource.assumeUnlistable
import com.todokanai.composepracticenew.datasource.localTreeBottomUp
import com.todokanai.composepracticenew.datasource.restoreListable
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.repository.OperationNotices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FtpUploaderUnlistedFolderTest {

    private val dir: File = Files.createTempDirectory("ftp-unlisted-upload-test").toFile()

    private val source = File(dir, "src").apply { mkdirs(); File(this, "a.txt").writeText("A") }

    private val locked = File(source, "locked").apply { mkdirs(); File(this, "hidden.txt").writeText("H") }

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
        restoreListable(locked)
        dir.localTreeBottomUp().forEach { it.file.delete() }
    }

    @Test
    fun `나열하지 못한 폴더는 원격에 만들지 않고 나머지만 올린 뒤 실패로 알린다`() {
        assumeUnlistable(locked)

        val result = runBlocking { uploader.upload(listOf(UploadSource(source.path, FtpUri("ftp://host/r")))) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("${source.name}/locked", FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED)))), result)
        assertEquals(listOf("/r/a.txt"), client.storeRequests)
        assertFalse("/r/locked" in client.makeDirectoryRequests)
    }
}
