package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.ui.model.AttributesInfo
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.ItemKind
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.SizeInfo
import com.todokanai.composepracticenew.ui.model.archiveSelectionSummaryOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.DateFormat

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

    private fun file(name: String, size: Long?, lastModified: Long? = null) =
        ArchiveEntry.File(name, size, lastModified, isEncrypted = false, ArchiveEntryKey.Item(name.hashCode()))

    private fun link(name: String, size: Long?) = ArchiveEntry.Link(name, size, null, ArchiveEntryKey.Item(name.hashCode()))

    private fun unsafe(name: String, size: Long?) = ArchiveEntry.UnsafePath(name, size, null, ArchiveEntryKey.UnsafePath(name.hashCode()))

    private fun folder(name: String, vararg entries: ArchiveEntry) =
        ArchiveEntry.Folder(name, null, ArchiveFolder(entries.toList()), ArchiveEntryKey.Folder(name))
}
