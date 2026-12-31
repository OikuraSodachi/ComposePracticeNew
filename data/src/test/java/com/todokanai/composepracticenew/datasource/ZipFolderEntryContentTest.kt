package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipFolderEntryContentTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dest by lazy { temp.newFolder("dest").canonicalFile }

    private val extraction = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    @Test
    fun `이름이 슬래시로 끝나는 항목에 내용이 있으면 폴더만 만들고 실패로 알리며 나머지 항목은 푼다`() {
        val zip = zipOf("d/" to "lost", "d/a.txt" to "A", "b.txt" to "B")

        assertEquals(contentFailureAt("d/"), unzip(zip))
        assertTrue(File(dest, "d").isDirectory)
        assertEquals("A", File(dest, "d/a.txt").readText())
        assertEquals("B", File(dest, "b.txt").readText())
    }

    @Test
    fun `폴더 속성이 있는 항목에 내용이 있어도 폴더만 만들고 실패로 알린다`() {
        val zip = zipOf("d" to "lost", "b.txt" to "B").also { markFirstEntryAsFolder(it) }

        assertEquals(contentFailureAt("d"), unzip(zip))
        assertTrue(File(dest, "d").isDirectory)
        assertEquals("B", File(dest, "b.txt").readText())
    }

    @Test
    fun `압축한 크기만 있는 빈 폴더 항목은 폴더로 풀고 성공한다`() {
        val zip = zipOf("d/" to "")
        assertTrue(ZipFile(zip).use { it.getEntry("d/").compressedSize } > 0)

        assertEquals(IoResult.Done, unzip(zip))
        assertTrue(File(dest, "d").isDirectory)
    }

    private fun contentFailureAt(path: String) = IoResult.PartiallyFailed(listOf(FailedItem(path, FailureReason.ArchiveFolderEntryHasContent)))

    private fun unzip(zip: File): IoResult<Unit> =
        runBlocking { extraction.unzip(zip.path, dest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {} }

    private fun zipOf(vararg entries: Pair<String, String>): File =
        temp.newFile("a.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { out ->
                entries.forEach { (name, content) -> out.putNextEntry(ZipEntry(name)); out.write(content.toByteArray()); out.closeEntry() }
            }
        }

    private fun markFirstEntryAsFolder(zip: File) {
        val bytes = zip.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val header = (0..bytes.size - 4).first { buffer.getInt(it) == CENTRAL_HEADER_SIGNATURE }
        buffer.putInt(header + EXTERNAL_ATTRIBUTES_OFFSET, DOS_FOLDER)
        zip.writeBytes(bytes)
    }

    private companion object {
        const val CENTRAL_HEADER_SIGNATURE = 0x02014b50
        const val EXTERNAL_ATTRIBUTES_OFFSET = 38
        const val DOS_FOLDER = 0x10
    }
}
