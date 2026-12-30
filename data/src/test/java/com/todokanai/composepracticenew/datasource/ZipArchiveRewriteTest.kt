package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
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
    fun `추가 정보가 256개 이상인 항목이 있으면 고칠 수 없는 압축 파일로 거부한다`() {
        rewriteOpens(zipWithExtraRecords(255))

        listOf(256, 257).forEach { count ->
            val thrown = assertThrows(LocalFailureException::class.java) { openLocked(zipWithExtraRecords(count)) }
            assertEquals(FailureReason.ArchiveNotModifiable("a.zip"), thrown.reason)
        }
    }

    private fun rewriteOpens(zip: File) = openLocked(zip).use { assertEquals("a.txt", it.fileHeaders.single().fileName) }

    private fun zipWithExtraRecords(count: Int): File = File(dir, "a.zip").also { zip ->
        val emptyRecord = byteArrayOf(0x77, 0x77, 0, 0)
        ZipOutputStream(zip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("a.txt").apply { extra = ByteArray(count * emptyRecord.size) { emptyRecord[it % emptyRecord.size] } })
            zos.closeEntry()
        }
    }

    private fun openLocked(archive: File) = runBlocking { rewrite.withLock(archive) { rewrite.openOriginal(it) } }

    private companion object {
        const val SPLIT_LENGTH = 65_536L
    }
}
