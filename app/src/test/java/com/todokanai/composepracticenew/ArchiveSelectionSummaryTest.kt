package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import com.todokanai.composepracticenew.ui.model.AttributesInfo
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.ItemKind
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.SizeInfo
import com.todokanai.composepracticenew.ui.model.archiveSelectionSummaryOf
import com.todokanai.composepracticenew.ui.model.archiveSizeInfoOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.DateFormat

/** [archiveSelectionSummaryOf]·[archiveSizeInfoOf]가 읽어 둔 압축 파일 목록으로 정보 다이얼로그 요약과 크기를 만드는지 검증하는 단위 테스트. */
class ArchiveSelectionSummaryTest {

    @Test
    fun `파일 하나면 압축 파일 이름부터의 위치와 확장자별 종류·수정 시각을 담고 크기는 계산 중이다`() {
        val summary = archiveSelectionSummaryOf(listOf(file("a.txt", 3, lastModified = 7L)), "x.zip", listOf("d", "e"))

        val expected = SelectionSummary.Single(
            name = "a.txt",
            location = "x.zip › d › e",
            attributes = AttributesInfo.Known(ItemKind.File("txt"), DateFormat.getDateTimeInstance().format(7L)),
            size = SizeInfo.Loading,
            childCount = null
        )
        assertEquals(expected, summary)
    }

    @Test
    fun `루트의 항목이면 위치는 압축 파일 이름이다`() {
        val summary = archiveSelectionSummaryOf(listOf(file("a.txt", 3)), "x.zip", emptyList()) as SelectionSummary.Single

        assertEquals("x.zip", summary.location)
    }

    @Test
    fun `폴더면 바로 아래 항목 수를 담고 수정 시각을 모르면 null이다`() {
        val summary = archiveSelectionSummaryOf(listOf(folder("dir", file("a", 1), folder("in"), link("l", 2))), "x.zip", emptyList()) as SelectionSummary.Single

        assertEquals(AttributesInfo.Known(ItemKind.Folder, lastModified = null), summary.attributes)
        assertEquals(ChildCountInfo.Known(3), summary.childCount)
    }

    @Test
    fun `링크와 압축 해제 위치 밖 경로 항목은 그 종류로 보인다`() {
        val linkSummary = archiveSelectionSummaryOf(listOf(link("l", 2)), "x.zip", emptyList()) as SelectionSummary.Single
        val unsafeSummary = archiveSelectionSummaryOf(listOf(unsafe("../u", 5)), "x.zip", emptyList()) as SelectionSummary.Single

        assertEquals(ItemKind.Link, (linkSummary.attributes as AttributesInfo.Known).kind)
        assertEquals(ItemKind.UnsafePath, (unsafeSummary.attributes as AttributesInfo.Known).kind)
    }

    @Test
    fun `여러 항목이면 개수를 담고 크기는 계산 중이다`() {
        assertEquals(SelectionSummary.Multiple(count = 2, size = SizeInfo.Loading), archiveSelectionSummaryOf(listOf(file("a", 1), file("b", 2)), "x.zip", emptyList()))
        assertEquals(SelectionSummary.Multiple(count = 0, size = SizeInfo.Loading), archiveSelectionSummaryOf(emptyList(), "x.zip", emptyList()))
    }

    @Test
    fun `크기는 폴더 아래 모든 항목과 링크·경로 밖 항목까지 더한다`() = runBlocking {
        val size = archiveSizeInfoOf(listOf(folder("dir", file("a", 1), folder("in", file("c", 4)), link("l", 2)), unsafe("../u", 5)))

        assertEquals(SizeInfo.Exact(readableFileSize_td(12)), size)
    }

    @Test
    fun `크기를 모르는 항목이 있으면 그 수와 함께 하한이다`() = runBlocking {
        val size = archiveSizeInfoOf(listOf(file("a", 1), folder("d", file("b", null), file("c", 2))))

        assertEquals(SizeInfo.AtLeastUnrecorded(readableFileSize_td(3), unrecordedCount = 1), size)
    }

    @Test
    fun `아무것도 고르지 않았으면 크기 0이다`() = runBlocking {
        assertEquals(SizeInfo.Exact(readableFileSize_td(0)), archiveSizeInfoOf(emptyList()))
    }

    @Test
    fun `크기 합이 Long을 넘으면 넘친 값이 아니라 범위를 넘었다고 보인다`() = runBlocking {
        assertEquals(SizeInfo.TooLarge, archiveSizeInfoOf(listOf(file("a", Long.MAX_VALUE), file("b", 1))))
    }

    @Test
    fun `깊이 중첩된 폴더도 스택이 넘치지 않고 크기를 더한다`() = runBlocking {
        val deep = (1..100_000).fold(folder("leaf", file("f", 1))) { inner, i -> folder("d$i", inner) }

        assertEquals(SizeInfo.Exact(readableFileSize_td(1)), archiveSizeInfoOf(listOf(deep)))
    }

    @Test
    fun `취소된 계산은 크기를 돌려주지 않고 멈춘다`() = runBlocking {
        var result: Result<SizeInfo>? = null
        launch {
            // 중단 지점이 없는 계산이라, 시작 전에 자기 작업을 취소해 항목마다의 취소 확인이 멈추게 하는지 본다
            coroutineContext.job.cancel()
            result = runCatching { archiveSizeInfoOf(listOf(file("a", 1))) }
        }.join()

        assertTrue(result?.exceptionOrNull() is CancellationException)
    }

    /** 키가 겹치지 않는 파일 항목. */
    private fun file(name: String, size: Long?, lastModified: Long? = null) =
        ArchiveEntry.File(name, size, lastModified, isEncrypted = false, ArchiveEntryKey.Item(name.hashCode()))

    /** 링크 항목. */
    private fun link(name: String, size: Long?) = ArchiveEntry.Link(name, size, null, ArchiveEntryKey.Item(name.hashCode()))

    /** 압축 해제 위치 밖을 가리키는 경로 항목. */
    private fun unsafe(name: String, size: Long?) = ArchiveEntry.UnsafePath(name, size, null, ArchiveEntryKey.Item(name.hashCode()))

    /** 수정 시각이 없는(경로로 만든) 폴더. */
    private fun folder(name: String, vararg entries: ArchiveEntry) =
        ArchiveEntry.Folder(name, null, ArchiveFolder(entries.toList()), ArchiveEntryKey.Folder(name))
}
