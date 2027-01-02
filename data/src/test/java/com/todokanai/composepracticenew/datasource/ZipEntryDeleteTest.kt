package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import org.junit.Assert.assertEquals
import org.junit.Test

class ZipEntryDeleteTest {

    @Test
    fun `고른 파일들만 지운다`() {
        val changes = planned(infos("a.txt", "b.txt", "c.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Item(2)))

        assertEquals(mapOf("a.txt" to null, "c.txt" to null), changes)
    }

    @Test
    fun `폴더 항목이 없는 폴더는 아래 항목마다 지운다`() {
        val changes = planned(infos("dir/x.txt", "dir/sub/y.txt", "other.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("dir")))

        assertEquals(mapOf("dir/x.txt" to null, "dir/sub/y.txt" to null), changes)
    }

    @Test
    fun `안쪽 폴더에서 고른 폴더는 폴더 항목과 아래 항목을 함께 지운다`() {
        val changes = planned(infos("top/", "top/dir/", "top/dir/x.txt", "top/keep.txt"), listOf("top"), setOf(ArchiveEntryKey.Folder("dir")))

        assertEquals(mapOf("top/dir/" to null, "top/dir/x.txt" to null), changes)
    }

    @Test
    fun `루트의 풀 수 없는 경로 항목도 지운다`() {
        val changes = planned(infos("../evil.txt", "ok.txt"), emptyList(), setOf(ArchiveEntryKey.UnsafePath(0)))

        assertEquals(mapOf("../evil.txt" to null), changes)
    }

    @Test
    fun `링크는 링크 자신만 지운다`() {
        val infos = listOf(entryInfo("l", ArchiveEntryKind.LINK), entryInfo("l.txt"))

        val changes = planned(infos, emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(mapOf("l" to null), changes)
    }

    @Test
    fun `이름이 같은 항목 중 하나만 골라도 고른 항목만 지운다`() {
        val plan = zipDeletePlanOf(infos("a.txt", "a.txt"), ArchiveFolderPath.ROOT, setOf(ArchiveEntryKey.Item(1)))

        assertEquals(listOf(ZipEntryEdit.Keep, ZipEntryEdit.Remove), plan.edits)
    }

    @Test
    fun `고른 폴더 항목 이름으로 시작하는 고르지 않은 항목은 남긴다`() {
        val changes = planned(infos("a/", "a/../b.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("a")))

        assertEquals(mapOf("a/" to null), changes)
    }

    private fun infos(vararg paths: String) = paths.map(::entryInfo)

    private fun planned(infos: List<ArchiveEntryInfo>, folderNames: List<String>, keys: Set<ArchiveEntryKey>): Map<String, String?> =
        zipDeletePlanOf(infos, ArchiveFolderPath(folderNames), keys).changesOf(infos.map { it.path })
}
