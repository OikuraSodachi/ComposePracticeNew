package com.todokanai.composepracticenew.datasource

import java.nio.file.NoSuchFileException
import com.todokanai.composepracticenew.model.FileSystemRefusal
import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class LocalTreeTransferTest {

    private val dir: File = Files.createTempDirectory("local-tree-transfer-test").toFile()
    private val source = File(dir, "src").apply { mkdirs(); File(this, "a.txt").writeText("AAAA") }
    private val target = File(dir, "dst").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `여유 공간을 조회하지 못하면 복사와 이동 모두 공간 부족이 아니라 조회 실패의 원인을 알리고 원본을 그대로 둔다`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { throw NoSuchFileException(it.path) }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val copied = runBlocking { transfer.copy(setOf(source.path), target.path, UnexpectedConflictResolver) {} }
        val moved = runBlocking { transfer.move(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        val gone = IoResult.ItemFailed(FailureReason.FileSystemRefused(target.path, FileSystemRefusal.NotFound))
        assertEquals(gone, copied)
        assertEquals(gone, moved)
        assertTrue(File(source, "a.txt").exists())
    }

    @Test
    fun `복사할 크기보다 여유 공간이 작으면 아무것도 복사하지 않고 공간 부족으로 실패한다`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { 1L }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.copy(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(1L, ((result as IoResult.ItemFailed).reason as FailureReason.NotEnoughSpace).freeBytes)
        assertFalse(File(target, "src").exists())
    }

    @Test
    fun `다른 파티션으로 옮길 때 대상에 여유 공간이 없으면 원본을 그대로 두고 실패한다`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { 0L }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(IoResult.ItemFailed(FailureReason.NoFreeSpace), result)
        assertTrue(File(source, "a.txt").exists())
        assertFalse(File(target, "src").exists())
    }

    @Test
    fun `다른 파티션으로 옮길 때 여유 공간이 있지만 모자라면 원본을 그대로 두고 필요한 공간과 함께 실패한다`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { 1L }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(1L, ((result as IoResult.ItemFailed).reason as FailureReason.NotEnoughSpace).freeBytes)
        assertTrue(File(source, "a.txt").exists())
        assertFalse(File(target, "src").exists())
    }

    @Test
    fun `다른 파티션 이동에서 한 항목이 입출력 실패로 멈추면 그 항목을 알리고 원본을 남기며 나머지 항목은 옮긴다(#504)`() {
        File(target, "src").writeText("file")
        val other = File(dir, "b.txt").apply { writeText("B") }
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(linkedSetOf(source.path, other.path), target.path, failingResolver) {} }

        assertEquals(listOf("src"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertTrue("원본이 남아야 함", File(source, "a.txt").exists())
        assertEquals("B", File(target, "b.txt").readText())
        assertFalse(other.exists())
    }

    @Test
    fun `같은 파티션 이동이 입출력 실패로 멈추면 그 항목을 알리고 원본을 남긴다`() {
        File(target, "src").apply { mkdirs(); File(this, "b.txt").writeText("B") }
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> true }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, failingResolver) {} }

        assertEquals(listOf("src"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertTrue("원본이 남아야 함", File(source, "a.txt").exists())
    }

    @Test
    fun `복사에서 폴더 안 한 파일이 입출력 실패로 멈춰도 형제 파일을 복사하고 실패한 파일을 알린다(#504)`() {
        mergeScenarioFailingAtB()
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.copy(setOf(source.path), target.path, mergingFailingResolver) {} }

        assertEquals(listOf("src/b.txt"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertEquals("AAAA", File(target, "src/a.txt").readText())
        assertEquals("C", File(target, "src/c.txt").readText())
    }

    @Test
    fun `다른 파티션 이동에서 폴더 안 한 파일이 실패해도 형제 파일을 옮기고 실패한 파일과 그 폴더만 원본에 남긴다(#504)`() {
        mergeScenarioFailingAtB()
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, mergingFailingResolver) {} }

        assertMovedExceptB(result)
    }

    @Test
    fun `같은 파티션 이동에서 폴더 안 한 파일이 실패해도 형제 파일을 옮기고 실패한 파일과 그 폴더만 원본에 남긴다(#504)`() {
        mergeScenarioFailingAtB()
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> true }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, mergingFailingResolver) {} }

        assertMovedExceptB(result)
    }

    @Test
    fun `복사에서 실패한 파일의 몫도 진행률에 넘겨 끝나기 전에 모든 파일과 바이트를 센다`() {
        mergeScenarioFailingAtB()
        val reports = mutableListOf<ProgressPhase>()
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        runBlocking { transfer.copy(setOf(source.path), target.path, mergingFailingResolver) { reports += it } }

        assertCountedAllBeforeComplete(reports)
    }

    @Test
    fun `같은 파티션 이동에서 실패한 파일의 몫도 진행률에 넘겨 끝나기 전에 모든 파일과 바이트를 센다`() {
        mergeScenarioFailingAtB()
        val reports = mutableListOf<ProgressPhase>()
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> true }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        runBlocking { transfer.move(setOf(source.path), target.path, mergingFailingResolver) { reports += it } }

        assertCountedAllBeforeComplete(reports)
    }

    @Test
    fun `같은 파티션 이동은 원본을 대상 아래로 옮긴다`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> true }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(IoResult.Done, result)
        assertEquals("AAAA", File(target, "src/a.txt").readText())
        assertFalse(source.exists())
    }

    @Test
    fun `다른 파티션 이동은 복사본과 그 이름을 장치에 기록한 뒤에 원본을 지운다(#430)`() {
        val synced = mutableListOf<Pair<String, Boolean>>()
        val original = File(source, "a.txt")
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = { synced += it.relativeTo(dir).invariantSeparatorsPath to original.exists() }, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(IoResult.Done, result)
        assertEquals(listOf("dst" to true, "dst/src/a.txt" to true, "dst/src" to true), synced)
        assertFalse(source.exists())
    }

    @Test
    fun `다른 파티션 이동에서 복사본을 장치에 기록하지 못하면 원본을 지우지 않고 실패한다(#430)`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = { if (it.isFile) throw IOException("기록 실패") }, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(listOf("src/a.txt"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertEquals("AAAA", File(source, "a.txt").readText())
    }

    @Test
    fun `복사는 원본이 남으므로 장치 기록을 기다리지 않는다(#430)`() {
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = { throw AssertionError("복사에서 기록함: $it") }, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.copy(setOf(source.path), target.path, UnexpectedConflictResolver) {} }

        assertEquals(IoResult.Done, result)
    }

    @Test
    fun `여러 항목 복사에서 한 항목이 입출력 실패로 멈춰도 나머지 항목을 복사하고 실패한 항목을 알린다(#502)`() {
        File(target, "src").writeText("file")
        val other = File(dir, "b.txt").apply { writeText("B") }
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = { Long.MAX_VALUE }, syncToDisk = {}, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.copy(linkedSetOf(source.path, other.path), target.path, failingResolver) {} }

        val failures = (result as IoResult.PartiallyFailed).failures
        assertEquals(listOf("src"), failures.map { it.path })
        assertEquals("B", File(target, "b.txt").readText())
    }

    private fun mergeScenarioFailingAtB() {
        File(source, "b.txt").writeText("new")
        File(source, "c.txt").writeText("C")
        File(target, "src").apply { mkdirs(); File(this, "b.txt").writeText("old") }
    }

    private fun assertMovedExceptB(result: IoResult<Unit>) {
        assertEquals(listOf("src/b.txt"), (result as IoResult.PartiallyFailed).failures.map { it.path })
        assertEquals(listOf("b.txt"), source.list()!!.toList())
        assertEquals("AAAA", File(target, "src/a.txt").readText())
        assertEquals("C", File(target, "src/c.txt").readText())
        assertEquals("old", File(target, "src/b.txt").readText())
    }

    private fun assertCountedAllBeforeComplete(reports: List<ProgressPhase>) {
        val beforeComplete = reports.dropLast(1).last()
        val bytes = beforeComplete.asBytes()
        assertEquals(8L, bytes.writtenBytes)
        assertEquals(3, bytes.fileIndex)
    }

    private val failingResolver = WriteConflictResolver { throw IOException("만들 수 없음") }

    private val mergingFailingResolver = WriteConflictResolver {
        if (it.kind == WriteConflictKind.Folder) ConflictChoice.PROCEED else throw IOException("만들 수 없음")
    }
}
