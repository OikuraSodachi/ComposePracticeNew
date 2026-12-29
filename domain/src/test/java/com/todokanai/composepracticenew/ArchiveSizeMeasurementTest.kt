package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveSizeMeasurement
import com.todokanai.composepracticenew.model.measureArchiveSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveSizeMeasurementTest {

    @Test
    fun `폴더 아래 모든 항목과 링크·경로 밖 항목까지 더한다`() = runBlocking {
        val size = measureArchiveSize(listOf(folder("dir", file("a", 1), folder("in", file("c", 4)), link("l", 2)), unsafe("../u", 5)), coroutineContext.job)

        assertEquals(ArchiveSizeMeasurement.Complete(12), size)
    }

    @Test
    fun `크기가 적히지 않은 항목이 있으면 그 수와 함께 하한이다`() = runBlocking {
        val size = measureArchiveSize(listOf(file("a", 1), folder("d", file("b", null), file("c", 2))), coroutineContext.job)

        assertEquals(ArchiveSizeMeasurement.LowerBound(3, unrecordedCount = 1), size)
    }

    @Test
    fun `항목이 없으면 크기 0이다`() = runBlocking {
        assertEquals(ArchiveSizeMeasurement.Complete(0), measureArchiveSize(emptyList(), coroutineContext.job))
    }

    @Test
    fun `합이 Long의 최댓값이면 넘친 것이 아니다`() = runBlocking {
        assertEquals(ArchiveSizeMeasurement.Complete(Long.MAX_VALUE), measureArchiveSize(listOf(file("a", Long.MAX_VALUE - 1), file("b", 1)), coroutineContext.job))
    }

    @Test
    fun `합이 Long을 넘으면 크기가 적히지 않은 항목이 있어도 넘쳤다고 알린다`() = runBlocking {
        assertEquals(ArchiveSizeMeasurement.Overflow, measureArchiveSize(listOf(file("a", Long.MAX_VALUE), file("b", 1)), coroutineContext.job))
        assertEquals(ArchiveSizeMeasurement.Overflow, measureArchiveSize(listOf(file("a", Long.MAX_VALUE), file("b", 1), file("c", null)), coroutineContext.job))
    }

    @Test
    fun `깊이 중첩된 폴더도 스택이 넘치지 않고 크기를 더한다`() = runBlocking {
        val deep = (1..100_000).fold(folder("leaf", file("f", 1))) { inner, i -> folder("d$i", inner) }

        assertEquals(ArchiveSizeMeasurement.Complete(1), measureArchiveSize(listOf(deep), coroutineContext.job))
    }

    @Test
    fun `취소된 계산은 크기를 돌려주지 않고 멈춘다`() = runBlocking {
        var result: Result<ArchiveSizeMeasurement>? = null
        launch {
            coroutineContext.job.cancel()
            result = runCatching { measureArchiveSize(listOf(file("a", 1)), coroutineContext.job) }
        }.join()

        assertTrue(result?.exceptionOrNull() is CancellationException)
    }

    @Test
    fun `크기가 적히지 않은 항목이 없는 하한은 만들 수 없다`() {
        assertThrows(IllegalArgumentException::class.java) { ArchiveSizeMeasurement.LowerBound(1, unrecordedCount = 0) }
    }

    private fun file(name: String, size: Long?) =
        ArchiveEntry.File(name, size, null, isEncrypted = false, ArchiveEntryKey.Item(name.hashCode()))

    private fun link(name: String, size: Long?) = ArchiveEntry.Link(name, size, null, ArchiveEntryKey.Item(name.hashCode()))

    private fun unsafe(name: String, size: Long?) = ArchiveEntry.UnsafePath(name, size, null, ArchiveEntryKey.UnsafePath(name.hashCode()))

    private fun folder(name: String, vararg entries: ArchiveEntry) =
        ArchiveEntry.Folder(name, null, ArchiveFolder(entries.toList()), ArchiveEntryKey.Folder(name))
}
