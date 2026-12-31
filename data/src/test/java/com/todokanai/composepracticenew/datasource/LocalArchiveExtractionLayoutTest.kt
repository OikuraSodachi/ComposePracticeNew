package com.todokanai.composepracticenew.datasource

import java.nio.file.NoSuchFileException
import com.todokanai.composepracticenew.model.FileSystemRefusal
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalArchiveExtractionLayoutTest {

    private val dir: File = Files.createTempDirectory("archive-layout-test").toFile()
    private val dest: File = File(dir, "dest").apply { mkdirs() }
    private val extraction = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { Long.MAX_VALUE }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `여유 공간을 조회하지 못하면 공간 부족이 아니라 조회 실패의 원인을 알리고 아무것도 풀지 않는다`() {
        val zip = zipOf("a.zip", "a.txt")
        val failing = LocalArchiveExtraction(setOf(ZipArchiveExtractor()), { throw NoSuchFileException(it.path) }, UnexpectedLeftoverDiscarder, Dispatchers.IO)

        val result = runBlocking {
            failing.unzip(zip.path, dest.path, ExtractLayout.IntoDestination, UnexpectedConflictResolver, UnexpectedPasswordProvider) {}
        }

        assertEquals(IoResult.ItemFailed(FailureReason.FileSystemRefused(dest.path, FileSystemRefusal.NotFound)), result)
        assertEquals(0, dest.list()!!.size)
    }

    @Test
    fun `폴더 항목 자리에 같은 이름의 파일이 있으면 종류가 엇갈린 겹침으로 묻고 건너뛰면 그 파일을 그대로 둔다`() {
        val zip = zipOf("a.zip", "empty/", "empty/inner.txt")
        File(dest, "empty").writeText("file")
        val asked = mutableListOf<WriteConflict>()

        val result = runBlocking {
            extraction.unzip(zip.path, dest.path, ExtractLayout.IntoDestination, skipping(asked), UnexpectedPasswordProvider) {}
        }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflictKind.TypeMismatch), asked.map { it.kind })
        assertEquals("file", File(dest, "empty").readText())
    }

    @Test
    fun `아카이브 폴더 자리에 같은 이름의 파일이 있으면 묻고 건너뛰면 그 아카이브를 풀지 않는다`() {
        val zip = zipOf("a.zip", "empty/")
        File(dest, "a").writeText("file")
        val asked = mutableListOf<WriteConflict>()

        val result = runBlocking {
            extraction.unzip(zip.path, dest.path, ExtractLayout.IntoArchiveFolder, skipping(asked), UnexpectedPasswordProvider) {}
        }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf(WriteConflict("a", dest.canonicalPath, WriteConflictKind.TypeMismatch)), asked.map { it.copy(folderPath = File(it.folderPath).canonicalPath) })
        assertEquals("file", File(dest, "a").readText())
    }

    @Test
    fun `루트 밖을 가리키는 항목은 풀지 않고 아카이브 폴더 기준 이름으로 실패를 알리며 나머지는 푼다`() {
        val zip = zipOf("a.zip", "../evil.txt", "ok.txt")

        val result = runBlocking {
            extraction.unzip(zip.path, dest.path, ExtractLayout.IntoArchiveFolder, skipping(mutableListOf()), UnexpectedPasswordProvider) {}
        }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("a/../evil.txt", FailureReason.UnsafeArchiveEntryPath))), result)
        assertEquals("x", File(dest, "a/ok.txt").readText())
        assertFalse(File(dest, "evil.txt").exists())
    }

    private fun skipping(asked: MutableList<WriteConflict>) = WriteConflictResolver { conflict ->
        asked += conflict
        ConflictChoice.SKIP
    }

    private fun zipOf(name: String, vararg entryNames: String): File =
        File(dir, name).also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                entryNames.forEach { entryName ->
                    zos.putNextEntry(ZipEntry(entryName))
                    if (!entryName.endsWith("/")) zos.write("x".toByteArray())
                    zos.closeEntry()
                }
            }
        }
}
