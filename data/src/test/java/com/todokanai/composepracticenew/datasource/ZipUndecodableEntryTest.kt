package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipUndecodableEntryTest {

    private val dir: File = Files.createTempDirectory("zip-undecodable-test").toFile()
    private val dest: File = File(dir, "dest").apply { mkdirs() }
    private val extraction = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `UTF-8이 아닌 이름의 ZIP은 풀지 않고 실패 결과로 돌려준다`() {
        val result = runBlocking { extraction.unzip(cp949Zip().path, dest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {} }

        assertTrue(result !is IoResult.Success)
        assertTrue(dest.list()!!.isEmpty())
    }

    @Test
    fun `이름에 U+FFFD가 든 파일을 압축한 ZIP은 같은 이름과 내용으로 풀린다`() {
        val source = File(dir, "source").apply { writeText("x") }
        val zip = File(dir, "a.zip")
        val entry = ArchiveSource.Regular("a\uFFFD.txt", source, source.length())
        ZipArchiveCompressor().write(listOf(entry), zip, password = null, ByteProgressTracker(source.length(), 1, onProgress = {}))

        val result = runBlocking { extraction.unzip(zip.path, dest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {} }

        assertEquals(IoResult.Done, result)
        assertEquals(mapOf("a\uFFFD.txt" to "x"), dest.listFiles()!!.associate { it.name to it.readText() })
    }

    @Test
    fun `UTF-8 표시가 없어도 바이트가 올바른 UTF-8이면 U+FFFD가 든 이름을 읽는다`() {
        val names = listOf("first.txt", "한글.txt", "a\uFFFD.txt", "last\uFFFD\uFFFD.txt")

        assertEquals(names, entryNamesOf(unflaggedZip(names.map { it.toByteArray() })))
    }

    @Test
    fun `번호로 나눈 ZIP에서도 U+FFFD가 든 이름을 읽고 해석하지 못한 이름은 거부한다`() {
        val names = List(20) { "$it\uFFFD.txt" }

        assertEquals(names, entryNamesOf(numberedZipOf("ok", unflaggedZip(names.map { it.toByteArray() }))))
        assertNameUnreadable(numberedZipOf("bad", unflaggedZip(names.map { it.toByteArray() } + TRUNCATED_NAME)))
    }

    @Test
    fun `U+FFFD와 바이트 수가 같은 잘린 문자도 해석하지 못한 이름으로 실패한다`() {
        assertNameUnreadable(unflaggedZip(listOf(TRUNCATED_NAME)))
    }

    @Test
    fun `U+FFFD가 든 올바른 이름 뒤에 해석하지 못한 이름이 있으면 실패한다`() {
        assertNameUnreadable(unflaggedZip(listOf("a\uFFFD.txt".toByteArray(), "한글.txt".toByteArray(Charset.forName("MS949")))))
    }

    @Test
    fun `고른 항목 밖에 UTF-8이 아닌 이름이 있어도 풀지 않고 실패한다`() {
        val zip = File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream(), Charset.forName("MS949")).use { zos ->
                listOf("a.txt", "한글.txt").forEach { name ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write("x".toByteArray())
                    zos.closeEntry()
                }
            }
        }
        val tracker = ByteProgressTracker(1, 1, onProgress = {})
        val writer = ArchiveEntryWriter(ExtractionRoot(dest), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {})

        val thrown = assertThrows(LocalFailureException::class.java) {
            ZipArchiveExtractor().extract(zip.path, writer, unexpectedPasswordSession(), tracker, ExtractionScope.Selected(mapOf(0 to "a.txt")))
        }

        assertEquals(FailureReason.ArchiveEntryNameUnreadable, thrown.reason)
        assertTrue(dest.list()!!.isEmpty())
    }

    @Test
    fun `해석하지 못한 이름이 있는 ZIP에는 이어 쓰지 않고 파일을 그대로 둔다`() {
        val zip = cp949Zip()
        val before = zip.readBytes()

        val thrown = assertThrows(LocalFailureException::class.java) { appendToZip(zip, password = null) { throw AssertionError("쓰지 않아야 함") } }

        assertEquals(FailureReason.ArchiveEntryNameUnreadable, thrown.reason)
        assertArrayEquals(before, zip.readBytes())
    }

    private fun entryNamesOf(zip: File): List<String> = ZipArchiveExtractor().entries(zip.path, unexpectedPasswordSession()).map { it.path }

    private fun assertNameUnreadable(zip: File) {
        val thrown = assertThrows(LocalFailureException::class.java) { entryNamesOf(zip) }
        assertEquals(FailureReason.ArchiveEntryNameUnreadable, thrown.reason)
    }

    private fun unflaggedZip(names: List<ByteArray>): File =
        File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream(), Charsets.ISO_8859_1).use { zos ->
                names.forEach { name ->
                    zos.putNextEntry(ZipEntry(String(name, Charsets.ISO_8859_1)))
                    zos.write("x".toByteArray())
                    zos.closeEntry()
                }
            }
        }

    private fun numberedZipOf(name: String, whole: File): File {
        val bytes = whole.readBytes().toList()
        bytes.chunked(bytes.size / 3 + 1).forEachIndexed { i, part -> File(dir, "$name.zip.00${i + 1}").writeBytes(part.toByteArray()) }
        return File(dir, "$name.zip.001")
    }

    private fun cp949Zip(): File =
        File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream(), Charset.forName("MS949")).use { zos ->
                zos.putNextEntry(ZipEntry("한글.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }

    private companion object {
        val TRUNCATED_NAME = byteArrayOf('a'.code.toByte(), 0xF0.toByte(), 0x9F.toByte(), 0x98.toByte())
    }
}
