package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipSymlinkEntryTest {

    private val dir: File = Files.createTempDirectory("zip-symlink-test").toFile()
    private val dest: File = File(dir, "dest").apply { mkdirs() }
    private val extraction = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `링크 항목은 만들지 않고 실패로 알리며 나머지 항목은 푼다`() {
        val zip = zipOf("a.txt" to REGULAR_FILE_MODE, "d/link" to SYMLINK_MODE)

        val result = runBlocking { extraction.unzip(zip.path, dest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("d/link", FailureReason.UnsupportedLink()))), result)
        assertEquals("a.txt", File(dest, "a.txt").readText())
        assertFalse(File(dest, "d/link").exists())
    }

    @Test
    fun `외부 속성의 Unix 모드가 링크일 때만 링크로 판별한다`() {
        assertTrue(isZipSymlink(attributesOf(SYMLINK_MODE)))
        assertFalse(isZipSymlink(attributesOf(REGULAR_FILE_MODE)))
        assertFalse(isZipSymlink(attributesOf(DIRECTORY_MODE)))
        assertFalse(isZipSymlink(byteArrayOf(0x20, 0, 0, 0)))
        assertFalse(isZipSymlink(null))
        assertFalse(isZipSymlink(byteArrayOf(0, 0)))
    }

    @Test
    fun `산정은 링크 항목을 파일로 세고 폴더는 세지 않는다`() {
        val zip = zipOf("d/" to DIRECTORY_MODE, "d/a.txt" to REGULAR_FILE_MODE, "d/l" to SYMLINK_MODE)

        val size = ZipArchiveExtractor().measure(zip.path, unexpectedPasswordSession(), ExtractionScope.Whole)

        assertEquals(ArchiveSize(knownBytes = "d/a.txt".length + "d/l".length.toLong(), fileCount = 2, unknownSizeCount = 0), size)
    }

    private fun zipOf(vararg entries: Pair<String, Int>): File {
        val file = File(dir, "a.zip")
        ZipOutputStream(file.outputStream()).use { zos ->
            entries.forEach { (name, _) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(name.toByteArray())
                zos.closeEntry()
            }
        }
        val bytes = file.readBytes()
        centralHeaderOffsetsOf(bytes).zip(entries) { offset, (_, mode) ->
            attributesOf(mode).copyInto(bytes, offset + EXTERNAL_ATTRIBUTES_OFFSET)
        }
        file.writeBytes(bytes)
        return file
    }

    private fun centralHeaderOffsetsOf(bytes: ByteArray): List<Int> {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return (0..bytes.size - 4).filter { buffer.getInt(it) == CENTRAL_HEADER_SIGNATURE }
    }

    private fun attributesOf(mode: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(mode shl 16).array()

    private companion object {
        const val CENTRAL_HEADER_SIGNATURE = 0x02014b50
        const val EXTERNAL_ATTRIBUTES_OFFSET = 38
        const val SYMLINK_MODE = 0xA1FF
        const val REGULAR_FILE_MODE = 0x81A4
        const val DIRECTORY_MODE = 0x41ED
    }
}
