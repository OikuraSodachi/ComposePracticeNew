package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LocalTreeTransferConflictTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val src by lazy { temp.newFolder("src") }
    private val dest by lazy { temp.newFolder("dest") }

    @Test
    fun `같은 이름이 없으면 묻지 않는다`() {
        File(src, "a.txt").writeText("new")
        val resolver = AnsweringResolver()

        assertEquals(IoResult.Done, copy(resolver, "a.txt"))

        assertEquals(emptyList<WriteConflict>(), resolver.asked)
        assertEquals("new", File(dest, "a.txt").readText())
    }

    @Test
    fun `복사에서 같은 이름의 파일을 건너뛰면 기존 파일을 그대로 둔다`() {
        File(src, "a.txt").writeText("new")
        File(dest, "a.txt").writeText("old")
        val resolver = AnsweringResolver { ConflictChoice.SKIP }

        assertEquals(IoResult.Done, copy(resolver, "a.txt"))

        assertEquals(listOf(WriteConflict("a.txt", dest.path, WriteConflictKind.File)), resolver.asked)
        assertEquals("old", File(dest, "a.txt").readText())
    }

    @Test
    fun `복사에서 같은 이름의 파일을 덮어쓰면 새 내용으로 바뀐다`() {
        File(src, "a.txt").writeText("new")
        File(dest, "a.txt").writeText("older content")

        assertEquals(IoResult.Done, copy(AnsweringResolver { ConflictChoice.PROCEED }, "a.txt"))

        assertEquals("new", File(dest, "a.txt").readText())
    }

    @Test
    fun `원본을 열지 못하면 묻지 않고 실패하며 같은 이름의 기존 파일을 비우지 않는다`() {
        File(dest, "a.txt").writeText("old")

        assertTrue(copy(AnsweringResolver(), "a.txt") !is IoResult.Success)

        assertEquals("old", File(dest, "a.txt").readText())
    }

    @Test
    fun `복사에서 폴더를 합치면 안쪽 항목을 하나씩 다시 묻는다`() {
        File(src, "dir").mkdir()
        File(src, "dir/same.txt").writeText("new")
        File(src, "dir/fresh.txt").writeText("fresh")
        File(dest, "dir").mkdir()
        File(dest, "dir/same.txt").writeText("old")
        File(dest, "dir/kept.txt").writeText("kept")
        val resolver = AnsweringResolver { if (it.kind == WriteConflictKind.Folder) ConflictChoice.PROCEED else ConflictChoice.SKIP }

        assertEquals(IoResult.Done, copy(resolver, "dir"))

        assertEquals(
            listOf(WriteConflictKind.Folder to "dir", WriteConflictKind.File to "same.txt"),
            resolver.asked.map { it.kind to it.name }
        )
        assertEquals("old", File(dest, "dir/same.txt").readText())
        assertEquals("fresh", File(dest, "dir/fresh.txt").readText())
        assertEquals("kept", File(dest, "dir/kept.txt").readText())
    }

    @Test
    fun `복사에서 폴더를 건너뛰면 안쪽은 묻지 않고 쓰지 않는다`() {
        File(src, "dir").mkdir()
        File(src, "dir/same.txt").writeText("new")
        File(dest, "dir").mkdir()
        File(dest, "dir/same.txt").writeText("old")
        val resolver = AnsweringResolver { ConflictChoice.SKIP }

        assertEquals(IoResult.Done, copy(resolver, "dir"))

        assertEquals(1, resolver.asked.size)
        assertEquals("old", File(dest, "dir/same.txt").readText())
    }

    @Test
    fun `파일 자리에 폴더가 있으면 종류가 엇갈린 겹침으로 묻는다`() {
        assumeFalse(System.getProperty("os.name").startsWith("Windows"))
        File(src, "a").writeText("file")
        File(dest, "a").mkdir()
        val resolver = AnsweringResolver { ConflictChoice.SKIP }

        assertEquals(IoResult.Done, copy(resolver, "a"))

        assertEquals(listOf(WriteConflictKind.TypeMismatch), resolver.asked.map { it.kind })
        assertTrue(File(dest, "a").isDirectory)
    }

    @Test
    fun `같은 파티션 이동에서 건너뛴 파일은 원래 자리에 남고 기존 파일도 그대로다`() {
        File(src, "a.txt").writeText("new")
        File(dest, "a.txt").writeText("old")

        assertEquals(IoResult.Done, move(AnsweringResolver { ConflictChoice.SKIP }, samePartition = true, "a.txt"))

        assertEquals("new", File(src, "a.txt").readText())
        assertEquals("old", File(dest, "a.txt").readText())
    }

    @Test
    fun `같은 파티션 이동에서 덮어쓰면 원본이 기존 파일을 대신한다`() {
        File(src, "a.txt").writeText("new")
        File(dest, "a.txt").writeText("old")

        assertEquals(IoResult.Done, move(AnsweringResolver { ConflictChoice.PROCEED }, samePartition = true, "a.txt"))

        assertFalse(File(src, "a.txt").exists())
        assertEquals("new", File(dest, "a.txt").readText())
    }

    @Test
    fun `같은 파티션 이동에서 겹치지 않는 파일은 묻지 않고 옮기며 자리 확보용 빈 파일을 남기지 않는다`() {
        File(src, "a.txt").writeText("new")
        val resolver = AnsweringResolver()

        assertEquals(IoResult.Done, move(resolver, samePartition = true, "a.txt"))

        assertEquals(emptyList<WriteConflict>(), resolver.asked)
        assertFalse(File(src, "a.txt").exists())
        assertEquals("new", File(dest, "a.txt").readText())
    }

    @Test
    fun `같은 파티션 이동에서 폴더를 합치고 일부를 건너뛰면 건너뛴 항목만 원본 폴더에 남는다`() {
        mergeScenario()

        assertEquals(IoResult.Done, move(mergeSkippingSame(), samePartition = true, "dir"))

        assertMergedSkippingSame()
    }

    @Test
    fun `교차 파티션 이동에서 폴더를 합치고 일부를 건너뛰면 건너뛴 항목만 원본 폴더에 남는다`() {
        mergeScenario()

        assertEquals(IoResult.Done, move(mergeSkippingSame(), samePartition = false, "dir"))

        assertMergedSkippingSame()
    }

    @Test
    fun `교차 파티션 이동에서 폴더를 모두 합치면 원본 폴더를 지운다`() {
        mergeScenario()

        assertEquals(IoResult.Done, move(AnsweringResolver { ConflictChoice.PROCEED }, samePartition = false, "dir"))

        assertFalse(File(src, "dir").exists())
        assertEquals("new", File(dest, "dir/same.txt").readText())
        assertEquals("fresh", File(dest, "dir/fresh.txt").readText())
    }

    private fun mergeScenario() {
        File(src, "dir").mkdir()
        File(src, "dir/same.txt").writeText("new")
        File(src, "dir/fresh.txt").writeText("fresh")
        File(dest, "dir").mkdir()
        File(dest, "dir/same.txt").writeText("old")
    }

    private fun mergeSkippingSame() =
        AnsweringResolver { if (it.kind == WriteConflictKind.Folder) ConflictChoice.PROCEED else ConflictChoice.SKIP }

    private fun assertMergedSkippingSame() {
        assertEquals(listOf("same.txt"), File(src, "dir").list()!!.toList())
        assertEquals("new", File(src, "dir/same.txt").readText())
        assertEquals("old", File(dest, "dir/same.txt").readText())
        assertEquals("fresh", File(dest, "dir/fresh.txt").readText())
    }

    @Test
    fun `같은 파티션 이동이 자리 확보용 빈 파일을 지우지 못하면 옮기지 못한 파일의 실패 원인에 그 사실을 담는다`() {
        File(src, "dir").mkdir()
        File(src, "dir/a.txt").writeText("a")
        File(src, "dir/b.txt").writeText("b")
        File(dest, "dir").mkdir()
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> true }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UndeletableLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking {
            transfer.move(setOf(File(src, "dir").path), dest.path, AnsweringResolver { ConflictChoice.PROCEED }) {
                if (File(dest, "dir").listFiles().orEmpty().any { it.length() > 0 }) File(src, "dir").listFiles()?.forEach { it.delete() }
            }
        }

        val reason = (result as IoResult.PartiallyFailed).failures.single().reason
        assertTrue("남은 빈 파일을 원인에 담아야 함: $result", reason is FailureReason.LeftoverNotRemoved && reason.removal == FailureReason.IoFailed(UNDELETABLE_MESSAGE))
    }

    @Test
    fun `복사에서 건너뛴 폴더의 안쪽 몫도 완료 전에 진행률에 넘긴다`() {
        File(src, "dir").mkdir()
        File(src, "dir/same.txt").writeText("new")
        File(src, "dir/x.txt").writeText("XX")
        File(dest, "dir").mkdir()
        val reports = mutableListOf<ProgressPhase>()

        val result = runBlocking {
            transfer(samePartition = false).copy(setOf(File(src, "dir").path), dest.path, AnsweringResolver { ConflictChoice.SKIP }) { reports += it }
        }

        assertEquals(IoResult.Done, result)
        val beforeComplete = reports.dropLast(1).last().asBytes()
        assertEquals(5L, beforeComplete.writtenBytes)
        assertEquals(2, beforeComplete.fileIndex)
    }

    private fun copy(resolver: WriteConflictResolver, vararg names: String): IoResult<Unit> = runBlocking {
        transfer(samePartition = false).copy(names.mapTo(LinkedHashSet()) { File(src, it).path }, dest.path, resolver) {}
    }

    private fun move(resolver: WriteConflictResolver, samePartition: Boolean, vararg names: String): IoResult<Unit> = runBlocking {
        transfer(samePartition).move(names.mapTo(LinkedHashSet()) { File(src, it).path }, dest.path, resolver) {}
    }

    private fun transfer(samePartition: Boolean) = LocalTreeTransfer(isSamePartition = { _, _ -> samePartition }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

    private class AnsweringResolver(
        private val answer: (WriteConflict) -> ConflictChoice = { throw AssertionError("예상하지 못한 충돌: $it") }
    ) : WriteConflictResolver {
        val asked = mutableListOf<WriteConflict>()

        override suspend fun resolve(conflict: WriteConflict): ConflictChoice {
            asked += conflict
            return answer(conflict)
        }
    }
}
