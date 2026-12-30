package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.ProgressPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalEntryMutatorDeleteTest {

    private val dir: File = Files.createTempDirectory("delete-test").toFile()
    private val mutator = LocalEntryMutator(Dispatchers.IO)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `디렉터리 트리를 모두 지우고 100퍼센트까지 보고한다`() = runBlocking {
        val target = File(dir, "target").apply { mkdirs() }
        File(target, "sub").mkdirs()
        File(target, "a.txt").writeText("A")
        File(target, "sub/b.txt").writeText("B")
        val reports = mutableListOf<ProgressPhase>()

        assertEquals(IoResult.Done, mutator.delete(setOf(target.path)) { reports += it })

        assertFalse(target.exists())
        assertEquals(100, reports.last().asCounted().percent)
    }

    @Test
    fun `이미 없는 경로는 삭제된 것으로 보고 실패하지 않는다`() = runBlocking {
        assertEquals(IoResult.Done, mutator.delete(setOf(File(dir, "missing").path)) {})
    }

    @Test
    fun `지우지 못한 항목이 있어도 나머지를 지우고 원인 항목만 알린다`() {
        val target = File(dir, "target").apply { mkdirs() }
        val locked = File(target, "locked").apply { mkdirs() }.let { File(it, "locked.txt").apply { writeText("L") } }
        val free = File(target, "free.txt").apply { writeText("F") }
        val mutator = LocalEntryMutator(Dispatchers.IO, refusingDeletionOf(locked))

        val result = runBlocking { mutator.delete(setOf(target.path)) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("target/locked/locked.txt", deletionRefusedAt(locked)))), result)
        assertFalse("지울 수 있는 항목은 지워야 함", free.exists())
        assertTrue(locked.exists())
    }

    @Test
    fun `첫 실패 뒤에도 끝까지 진행해 서로 다른 폴더의 실패를 모두 모은다`() {
        val target = File(dir, "target").apply { mkdirs() }
        val lockedA = File(target, "a").apply { mkdirs() }.let { File(it, "x.txt").apply { writeText("X") } }
        val lockedB = File(target, "b").apply { mkdirs() }.let { File(it, "y.txt").apply { writeText("Y") } }
        val mutator = LocalEntryMutator(Dispatchers.IO, refusingDeletionOf(lockedA, lockedB))

        val result = runBlocking { mutator.delete(setOf(target.path)) {} }

        assertEquals(setOf("target/a/x.txt", "target/b/y.txt"), (result as IoResult.PartiallyFailed).failures.map { it.path }.toSet())
    }

    @Test
    fun `지우지 못한 항목을 품은 상위 폴더는 삭제를 시도하지 않는다`() {
        val target = File(dir, "target").apply { mkdirs() }
        val sub = File(target, "sub").apply { mkdirs() }
        val locked = File(sub, "locked.txt").apply { writeText("L") }
        val attempts = mutableListOf<File>()
        val mutator = LocalEntryMutator(Dispatchers.IO) { file -> attempts += file; refusingDeletionOf(locked)(file) }

        runBlocking { mutator.delete(setOf(target.path)) {} }

        assertEquals(listOf(locked), attempts)
    }

    @Test
    fun `지우지 못한 항목을 품은 상위 폴더는 넘어간 항목으로 센다`() {
        val target = File(dir, "target").apply { mkdirs() }
        val locked = File(target, "sub").apply { mkdirs() }.let { File(it, "locked.txt").apply { writeText("L") } }
        val mutator = LocalEntryMutator(Dispatchers.IO, refusingDeletionOf(locked))
        val reports = mutableListOf<ProgressPhase>()

        runBlocking { mutator.delete(setOf(target.path)) { reports += it } }

        assertEquals(
            listOf(
                ProgressPhase.Counted(1, passedOver = 0, 3, "locked.txt"),
                ProgressPhase.Counted(2, passedOver = 1, 3, "sub"),
                ProgressPhase.Counted(3, passedOver = 2, 3, "target")
            ),
            reports.filterIsInstance<ProgressPhase.Counted>()
        )
    }

    @Test
    fun `여러 대상을 지우면 진행률을 작업 전체로 보고하고 대상마다 처음으로 돌아가지 않는다`() = runBlocking {
        val first = File(dir, "a").apply { mkdirs() }.also { File(it, "x.txt").writeText("X") }
        val second = File(dir, "b").apply { mkdirs() }.also { File(it, "y.txt").writeText("Y"); File(it, "z.txt").writeText("Z") }
        val reports = mutableListOf<ProgressPhase>()

        assertEquals(IoResult.Done, mutator.delete(setOf(first.path, second.path)) { reports += it })

        assertEquals(ProgressPhase.Starting, reports.first())
        val counted = reports.drop(1)
        assertTrue(reports.toString(), counted.all { it.asCounted().total == 5 })
        assertEquals((1..5).toList(), counted.map { it.asCounted().processed })
        val progresses = counted.map { it.asCounted().percent }
        assertEquals("진행률이 줄어들면 안 됨: $progresses", progresses.sorted(), progresses)
        assertEquals(100, progresses.last())
    }

    @Test
    fun `대상 자신을 지우지 못하면 대상 이름만으로 알린다`() {
        val file = File(dir, "a.txt").apply { writeText("A") }
        val mutator = LocalEntryMutator(Dispatchers.IO, refusingDeletionOf(file))

        val result = runBlocking { mutator.delete(setOf(file.path)) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("a.txt", deletionRefusedAt(file)))), result)
    }

    @Test
    fun `여러 대상 중 한 대상의 폴더 안 항목을 지우지 못하면 그 대상 이름 아래 경로로 알리고 나머지 대상은 지운다`() {
        val target = File(dir, "dir").apply { mkdirs() }
        val locked = File(target, "sub").apply { mkdirs() }.let { File(it, "x.txt").apply { writeText("X") } }
        val other = File(dir, "ok.txt").apply { writeText("O") }
        val mutator = LocalEntryMutator(Dispatchers.IO, refusingDeletionOf(locked))

        val result = runBlocking { mutator.delete(setOf(target.path, other.path)) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("dir/sub/x.txt", deletionRefusedAt(locked)))), result)
        assertFalse(other.exists())
    }

    @Test
    fun `내용이 있는 폴더를 나열하지 못해 지우지 못하면 나열하지 못한 원인을 알린다`() {
        val target = File(dir, "target").apply { mkdirs() }
        val locked = File(target, "locked").apply { mkdirs() }.also { File(it, "x.txt").writeText("X") }

        val result = withUnlistable(locked) { mutator.delete(setOf(target.path)) {} }

        assertEquals(IoResult.PartiallyFailed(listOf(FailedItem("target/locked", FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED)))), result)
    }

    @Test
    fun `나열하지 못한 폴더라도 비어 있으면 지운다`() {
        val locked = File(dir, "locked").apply { mkdirs() }

        val result = withUnlistable(locked) { mutator.delete(setOf(locked.path)) {} }

        assertEquals(IoResult.Done, result)
        assertFalse(locked.exists())
    }

    private fun <T> withUnlistable(folder: File, block: suspend () -> T): T =
        try {
            assumeUnlistable(folder)
            runBlocking { block() }
        } finally {
            restoreListable(folder)
        }
}
