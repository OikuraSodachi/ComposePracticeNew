package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class ArchiveEntryWriterTest {

    private val dir: File = Files.createTempDirectory("archive-entry-writer-test").toFile()
    private val root = File(dir, "out").also { it.mkdirs() }
    private val tracker = ByteProgressTracker(1, 1, onProgress = {})
    private val writer = ArchiveEntryWriter(ExtractionRoot(root), UnexpectedConflictAsk, tracker, UnexpectedLeftoverDiscarder, {})

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `폴더 항목은 빈 디렉터리로 만든다`() {
        writer.createFolder("empty/")
        writer.createFolder("a/b")

        assertTrue(File(root, "empty").isDirectory)
        assertTrue(File(root, "a/b").isDirectory)
    }

    @Test
    fun `파일 항목은 부모 디렉터리를 만들고 그 위치에 쓴다`() {
        writer.openFile("d/e/a.txt", null)!!.use { it.write("hi".toByteArray()) }

        assertEquals("hi", File(root, "d/e/a.txt").readText())
    }

    @Test
    fun `루트 밖이나 루트 자신을 가리키는 항목만 그 이름으로 실패 항목에 남긴다`() {
        assertNull(writer.openFile("../evil.txt", null))
        writer.createFolder("../evil/")
        writer.createFolder("./")

        assertEquals(listOf("../evil.txt", "../evil/", "./").map { FailedItem(it, FailureReason.UnsafeArchiveEntryPath) }, writer.failures)
        assertEquals(listOf("out"), dir.list()!!.toList())
    }

    @Test
    fun `이름에 NUL이 든 항목은 실패 항목에 남기고 다음 항목을 계속 푼다`() {
        assertNull(writer.openFile("a\u0000b.txt", null))
        writer.openFile("c.txt", null)!!.use { it.write("hi".toByteArray()) }

        assertEquals(listOf(FailedItem("a\u0000b.txt", FailureReason.UnsafeArchiveEntryPath)), writer.failures)
        assertEquals("hi", File(root, "c.txt").readText())
    }

    @Test
    fun `내용이 있는 폴더 항목은 폴더만 만들고 실패 항목에 한 번만 남긴다`() {
        writer.createFolderWithoutContent("d/")
        writer.createFolderWithoutContent("../evil/")

        assertEquals(
            listOf(FailedItem("d/", FailureReason.ArchiveFolderEntryHasContent), FailedItem("../evil/", FailureReason.UnsafeArchiveEntryPath)),
            writer.failures,
        )
        assertTrue(File(root, "d").isDirectory)
    }

    @Test
    fun `링크 항목은 만들지 않고 그 이름으로 링크 실패 항목에 남긴다`() {
        writer.skipLink("d/link", 6)

        assertEquals(listOf(FailedItem("d/link", FailureReason.UnsupportedLink())), writer.failures)
        assertTrue(root.list()!!.isEmpty())
    }

    @Test
    fun `링크 항목은 진행률에서 처리한 파일 하나와 그 크기로 넘긴다`() {
        writer.skipLink("d/link", 6)

        val mark = tracker.mark()
        assertEquals(1, mark.fileIndex)
        assertEquals(6L, mark.writtenBytes)
    }

    @Test
    fun `폴더나 파일을 만들지 못하면 IOException으로 알린다`() {
        assumeTrue(root.setWritable(false) && !canCreateIn(root))
        try {
            assertThrows(IOException::class.java) { writer.createFolder("a/") }
            assertThrows(IOException::class.java) { writer.openFile("b.txt", null) }
        } finally {
            root.setWritable(true)
        }
    }

    private fun canCreateIn(folder: File): Boolean =
        try {
            File(folder, "probe").let { it.createNewFile() && it.delete() }
        } catch (e: IOException) {
            false
        }
}
