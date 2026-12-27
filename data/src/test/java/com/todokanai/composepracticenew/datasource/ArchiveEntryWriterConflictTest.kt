package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveEntryWriterConflictTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val root by lazy { temp.newFolder("root").canonicalFile }

    private val asked = mutableListOf<WriteConflict>()

    private val reports = mutableListOf<ProgressPhase>()

    private val tracker = ByteProgressTracker(6, 2, onProgress = { reports += it })

    @Test
    fun `이미 있는 폴더는 묻지 않고 합친다`() {
        File(root, "dir").mkdir()
        File(root, "dir/kept.txt").writeText("kept")

        writer { throw AssertionError("예상하지 못한 충돌: $it") }.createFolder("dir/")

        assertEquals("kept", File(root, "dir/kept.txt").readText())
    }

    @Test
    fun `같은 이름의 파일을 건너뛰면 열지 않고 실패 항목으로 남기지 않는다`() {
        File(root, "a.txt").writeText("old")
        val writer = writer { ConflictChoice.SKIP }

        assertNull(writer.openFile("a.txt", null))

        assertEquals(listOf(WriteConflict("a.txt", root.path, WriteConflictKind.File)), asked)
        assertEquals(emptyList<FailedItem>(), writer.failures)
        assertEquals("old", File(root, "a.txt").readText())
    }

    @Test
    fun `같은 이름의 파일을 덮어쓰면 비우고 연다`() {
        File(root, "a.txt").writeText("older content")

        writer { ConflictChoice.PROCEED }.openFile("a.txt", null)!!.use { it.write("new".toByteArray()) }

        assertEquals("new", File(root, "a.txt").readText())
    }

    @Test
    fun `폴더 자리에 파일이 있으면 한 번만 묻고 그 아래 항목은 묻지 않고 건너뛴다`() {
        File(root, "dir").writeText("file in the way")
        val writer = writer { ConflictChoice.SKIP }

        assertNull(writer.openFile("dir/a.txt", null))
        assertNull(writer.openFile("dir/sub/b.txt", null))
        writer.createFolder("dir/sub/")
        writer.createFolderWithoutContent("dir/content/")

        assertEquals(listOf(WriteConflictKind.TypeMismatch), asked.map { it.kind })
        assertEquals(emptyList<FailedItem>(), writer.failures)
        assertTrue(File(root, "dir").isFile)
    }

    @Test
    fun `쓰지 않은 파일 항목은 묻고 건너뛰었든 루트 밖이든 진행률에서 처리한 것으로 넘긴다`() {
        File(root, "a.txt").writeText("old")
        val writer = writer { ConflictChoice.SKIP }

        assertNull(writer.openFile("a.txt", 4))
        assertNull(writer.openFile("../evil.txt", 2))

        val last = reports.last().asBytes()
        assertEquals(2, last.fileIndex)
        assertEquals(6L, last.writtenBytes)
    }

    private fun writer(answer: (WriteConflict) -> ConflictChoice) =
        ArchiveEntryWriter(ExtractionRoot(root), { conflict -> asked += conflict; answer(conflict) }, tracker, UnexpectedLeftoverDiscarder, {})
}
