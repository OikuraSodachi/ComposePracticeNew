package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipArchiveExtractorIntegrityTest {

    private val dir: File = Files.createTempDirectory("zip-extractor-integrity-test").toFile()
    private val out = File(dir, "out")

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `손상되지 않은 항목은 그대로 푼다`() {
        val zip = storedZipOf(CONTENT)

        extract(zip)

        assertEquals(CONTENT, File(out, "a.txt").readText())
    }

    @Test
    fun `데이터가 바뀌어 CRC가 맞지 않는 항목은 항목 이름을 담은 IOException으로 멈춘다`() {
        val zip = storedZipOf(CONTENT).also { corrupt(it) }

        val thrown = assertThrows(IOException::class.java) { extract(zip) }

        assertTrue(thrown.message!!.contains("a.txt"))
        assertTrue(thrown.message!!.contains("crc", ignoreCase = true))
    }

    @Test
    fun `0바이트 파일은 빈 아카이브로 풀지 않고 산정·목록 읽기·압축 해제 모두 IOException으로 멈춘다`() {
        val zip = File(dir, "empty.zip").apply { createNewFile() }

        assertThrows(IOException::class.java) { ZipArchiveExtractor().measure(zip.path, unexpectedPasswordSession(), ExtractionScope.Whole) }
        assertThrows(IOException::class.java) { ZipArchiveExtractor().entries(zip.path, unexpectedPasswordSession()) }
        assertThrows(IOException::class.java) { extract(zip) }
    }

    @Test
    fun `끝 레코드만 있는 정상적인 빈 ZIP은 실패하지 않고 아무것도 풀지 않는다`() {
        val zip = File(dir, "empty.zip").apply { writeBytes(EMPTY_ZIP) }

        extract(zip)

        assertEquals(emptyList<File>(), out.listFiles().orEmpty().toList())
    }

    @Test
    fun `CRC가 맞지 않는 항목에서 멈춰도 앞서 만든 항목은 남긴다`() {
        val zip = storedZipOf("good.txt" to "good", "bad.txt" to CONTENT).also { corrupt(it) }

        assertThrows(IOException::class.java) { extract(zip) }

        assertEquals("good", File(out, "good.txt").readText())
    }

    private fun extract(zip: File) = ByteProgressTracker(1, 1, onProgress = {}).let { tracker ->
        ZipArchiveExtractor().extract(zip.path, ArchiveEntryWriter(ExtractionRoot(out), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {}), unexpectedPasswordSession(), tracker, ExtractionScope.Whole)
    }

    private fun storedZipOf(content: String): File = storedZipOf("a.txt" to content)

    private fun storedZipOf(vararg entries: Pair<String, String>): File =
        File(dir, "test.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                entries.forEach { (name, content) ->
                    val bytes = content.toByteArray()
                    zos.putNextEntry(ZipEntry(name).apply { method = ZipEntry.STORED; size = bytes.size.toLong(); compressedSize = size; crc = crcOf(content) })
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
        }

    private fun corrupt(zip: File) {
        val bytes = zip.readBytes()
        val at = String(bytes, Charsets.ISO_8859_1).indexOf(CONTENT)
        bytes[at] = 'X'.code.toByte()
        zip.writeBytes(bytes)
    }

    private fun crcOf(content: String): Long = CRC32().apply { update(content.toByteArray()) }.value

    private companion object {
        const val CONTENT = "integrity-check-content"
        val EMPTY_ZIP = byteArrayOf(0x50, 0x4B, 0x05, 0x06) + ByteArray(18)
    }
}
