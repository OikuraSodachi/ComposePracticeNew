package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class ZipArchiveRewriteTest {

    private val dir: File = Files.createTempDirectory("zip-archive-rewrite-test").toFile()
    private val rewrite = ZipArchiveRewrite({ Long.MAX_VALUE }, {}, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `없는 파일은 NoSuchFileException으로, 폴더와 0바이트 파일은 읽지 못하는 압축 파일로 거부하고 아무것도 만들지 않는다`() {
        val none = File(dir, "none.zip")
        assertThrows(NoSuchFileException::class.java) { openLocked(none) }
        assertFalse(none.exists())

        val folder = File(dir, "d.zip").apply { mkdir() }
        val empty = File(dir, "e.zip").apply { createNewFile() }
        listOf(folder, empty).forEach { archive ->
            val thrown = assertThrows(LocalFailureException::class.java) { openLocked(archive) }
            assertEquals(FailureReason.UnreadableArchive(archive.name), thrown.reason)
        }
        assertEquals(0L, empty.length())
    }

    @Test
    fun `PKWARE 분할 ZIP의 목록 파일은 이름으로는 바꿀 수 있어도 열 때 거부한다`() {
        val src = File(dir, "src.bin").apply { writeBytes(Random(0).nextBytes(70 * 1024)) }
        val zip = File(dir, "a.zip")
        ZipFile(zip).use { it.createSplitZipFile(listOf(src), ZipParameters(), true, SPLIT_LENGTH) }

        assertTrue(rewrite.canModify(zip.path))
        val thrown = assertThrows(LocalFailureException::class.java) { openLocked(zip) }
        assertEquals(FailureReason.ArchiveNotModifiable("a.zip"), thrown.reason)
    }

    @Test
    fun `헤더가 손상된 원본은 읽지 못하는 압축 파일로 거부한다`() {
        val zip = zipWithShortZip64Field(File(dir, "a.zip"))

        val thrown = assertThrows(LocalFailureException::class.java) { openLocked(zip) }

        assertEquals(FailureReason.UnreadableArchive("a.zip"), thrown.reason)
    }

    @Test
    fun `zip4j가 다 읽지 못한 추가 정보가 있으면 고칠 수 없는 압축 파일로 거부한다`() {
        listOf(emptyRecords(256), PADDING).forEach { extra ->
            openLocked(zipWithListedExtra(extra)).use { assertEquals("a.txt", it.fileHeaders.single().fileName) }
        }

        listOf(emptyRecords(257), emptyRecords(1) + RECORD_LONGER_THAN_FIELD, emptyRecords(1) + PADDING).forEach { extra ->
            val thrown = assertThrows(LocalFailureException::class.java) { openLocked(zipWithListedExtra(extra)) }
            assertEquals(FailureReason.ArchiveNotModifiable("a.zip"), thrown.reason)
        }
    }

    @Test
    fun `사본을 다시 열 수 없으면 원본을 교체하지 않고 실패한다`() {
        val zip = zipWithListedExtra(ByteArray(0))
        val before = zip.readBytes()

        val result = runBlocking {
            rewrite.modify(zip.path) { locked ->
                rewrite.replaceWithCopy(locked, requiredBytes = 0, ByteProgressTracker(1, 1, onProgress = {})) { it.writeText("not a zip archive, just text") }
            }
        }

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveNotModifiable("a.zip")), result)
        assertArrayEquals(before, zip.readBytes())
        assertEquals(listOf("a.zip"), dir.list()!!.toList())
    }

    @Test
    fun `바꿀 수 없는 이름이면 고치는 일을 실행하지 않고 실패한다`() {
        listOf("a.rar", "a.zip.001", "a.z01").forEach { name ->
            var executed = false

            val result = runBlocking { rewrite.modify(File(dir, name).path) { IoResult.Done.also { executed = true } } }

            assertEquals(IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(name)), result)
            assertFalse(executed)
        }
    }

    private fun emptyRecords(count: Int): ByteArray = ByteArray(count * EMPTY_RECORD.size) { EMPTY_RECORD[it % EMPTY_RECORD.size] }

    private fun zipWithListedExtra(extra: ByteArray): File = File(dir, "a.zip").also { zip ->
        ZipOutputStream(zip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("a.txt"))
            zos.closeEntry()
        }
        val old = zip.readBytes()
        val end = old.size - END_RECORD_BYTES
        val new = ByteBuffer.wrap(old.copyOfRange(0, end) + extra + old.copyOfRange(end, old.size)).order(ByteOrder.LITTLE_ENDIAN)
        val listing = new.getInt(end + extra.size + LISTING_OFFSET_IN_END_RECORD)
        new.putShort(listing + EXTRA_LENGTH_IN_LISTING, extra.size.toShort())
        new.putInt(end + extra.size + LISTING_SIZE_IN_END_RECORD, end + extra.size - listing)
        zip.writeBytes(new.array())
    }

    private fun openLocked(archive: File): ZipFile =
        runBlocking { rewrite.modify(archive.path) { IoResult.Success(rewrite.openOriginal(it)) } }.valueOr { error("$it") }

    private companion object {
        const val SPLIT_LENGTH = 65_536L
        const val LISTING_SIZE_IN_END_RECORD = 12
        const val LISTING_OFFSET_IN_END_RECORD = 16
        const val EXTRA_LENGTH_IN_LISTING = 30
        val EMPTY_RECORD = byteArrayOf(0x77, 0x77, 0, 0)
        val RECORD_LONGER_THAN_FIELD = byteArrayOf(0x77, 0x77, 100, 0)
        val PADDING = ByteArray(3)
    }
}
