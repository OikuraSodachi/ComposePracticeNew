package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import org.junit.Assert.assertEquals
import org.junit.Test

class ZipEntryDeleteTest {

    @Test
    fun `고른 파일들만 지운다`() {
        val plan = planned(infos("a.txt", "b.txt", "c.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Item(2)))

        assertEquals(listOf(removeStep("a.txt", "c.txt")), plan.steps)
    }

    @Test
    fun `폴더 항목이 없는 폴더는 아래 항목마다 지운다`() {
        val plan = planned(infos("dir/x.txt", "dir/sub/y.txt", "other.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("dir")))

        assertEquals(listOf(removeStep("dir/x.txt", "dir/sub/y.txt")), plan.steps)
    }

    @Test
    fun `안쪽 폴더에서 고른 폴더는 폴더 항목과 아래 항목을 함께 지운다`() {
        val plan = planned(infos("top/", "top/dir/", "top/dir/x.txt", "top/keep.txt"), listOf("top"), setOf(ArchiveEntryKey.Folder("dir")))

        assertEquals(listOf(removeStep("top/dir/", "top/dir/x.txt")), plan.steps)
    }

    @Test
    fun `루트의 풀 수 없는 경로 항목도 지운다`() {
        val plan = planned(infos("../evil.txt", "ok.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(listOf(removeStep("../evil.txt")), plan.steps)
    }

    @Test
    fun `링크는 링크 자신만 지운다`() {
        val infos = listOf(entryInfo("l", ArchiveEntryKind.LINK), entryInfo("l.txt"))

        val plan = planned(infos, emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(listOf(removeStep("l")), plan.steps)
    }

    @Test
    fun `이름이 같은 다른 항목까지 지워지면 바꾸지 않고 실패한다`() {
        val result = planOf(infos("a.txt", "a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    @Test
    fun `고른 폴더 항목 이름으로 시작하는 고르지 않은 항목까지 지워지면 실패한다`() {
        val result = planOf(infos("a/", "a/../b.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("a")))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    private fun infos(vararg paths: String) = paths.map(::entryInfo)

    private fun planOf(infos: List<ArchiveEntryInfo>, folderNames: List<String>, keys: Set<ArchiveEntryKey>) = zipDeletePlanOf(infos, folderNames, keys, ARCHIVE)

    private fun planned(infos: List<ArchiveEntryInfo>, folderNames: List<String>, keys: Set<ArchiveEntryKey>): ZipEditPlan {
        val result = planOf(infos, folderNames, keys)
        return (result as? IoResult.Success)?.value ?: throw AssertionError("계획을 정하지 못함: $result")
    }

    private companion object {
        const val ARCHIVE = "a.zip"
    }
}
