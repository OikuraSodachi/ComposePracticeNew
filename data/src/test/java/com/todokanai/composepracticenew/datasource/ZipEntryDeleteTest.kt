package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** [zipDeletePlanOf]가 고른 항목만 지우는 계획을 정하고, 고르지 않은 항목까지 지워지면 실패하는지 검증하는 단위 테스트. */
class ZipEntryDeleteTest {

    @Test
    fun `고른 파일들만 지운다`() {
        val plan = planned(infos("a.txt", "b.txt", "c.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Item(2)))

        assertEquals(listOf(remove("a.txt", "c.txt")), plan.steps)
    }

    @Test
    fun `폴더 항목이 없는 폴더는 아래 항목마다 지운다`() {
        val plan = planned(infos("dir/x.txt", "dir/sub/y.txt", "other.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("dir")))

        assertEquals(listOf(remove("dir/x.txt", "dir/sub/y.txt")), plan.steps)
    }

    @Test
    fun `안쪽 폴더에서 고른 폴더는 폴더 항목과 아래 항목을 함께 지운다`() {
        val plan = planned(infos("top/", "top/dir/", "top/dir/x.txt", "top/keep.txt"), listOf("top"), setOf(ArchiveEntryKey.Folder("dir")))

        assertEquals(listOf(remove("top/dir/", "top/dir/x.txt")), plan.steps)
    }

    @Test
    fun `루트의 풀 수 없는 경로 항목도 지운다`() {
        val plan = planned(infos("../evil.txt", "ok.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(listOf(remove("../evil.txt")), plan.steps)
    }

    @Test
    fun `링크는 링크 자신만 지운다`() {
        val infos = listOf(info("l", ArchiveEntryKind.LINK), info("l.txt"))

        val plan = planned(infos, emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(listOf(remove("l")), plan.steps)
    }

    @Test
    fun `이름이 같은 다른 항목까지 지워지면 바꾸지 않고 실패한다`() {
        val result = planOf(infos("a.txt", "a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    @Test
    fun `고른 폴더 항목 이름으로 시작하는 고르지 않은 항목까지 지워지면 실패한다`() {
        // 정규화하면 다른 폴더(`b`)지만 원래 이름은 `a/`로 시작한다 — zip4j는 `a/`를 지우며 함께 지운다
        val result = planOf(infos("a/", "a/../b.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("a")))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    /** 지우기 단계. */
    private fun remove(vararg names: String) = ZipEditStep.Remove(names.toList())

    /** [paths]의 목록 정보들. '/'로 끝나면 폴더다. */
    private fun infos(vararg paths: String) = paths.map(::info)

    /** [path]의 목록 정보. '/'로 끝나면 폴더다. */
    private fun info(path: String) = info(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE)

    /** 종류가 [kind]인 [path]의 목록 정보. */
    private fun info(path: String, kind: ArchiveEntryKind) = ArchiveEntryInfo(path, kind, size = 1, lastModifiedMillis = 0, isEncrypted = false)

    /** 계획을 정한다. */
    private fun planOf(infos: List<ArchiveEntryInfo>, folderNames: List<String>, keys: Set<ArchiveEntryKey>) = zipDeletePlanOf(infos, folderNames, keys, ARCHIVE)

    /** 계획을 정하고, 성공했으면 그 계획을 돌려준다. */
    private fun planned(infos: List<ArchiveEntryInfo>, folderNames: List<String>, keys: Set<ArchiveEntryKey>): ZipEditPlan {
        val result = planOf(infos, folderNames, keys)
        return (result as? IoResult.Success)?.value ?: throw AssertionError("계획을 정하지 못함: $result")
    }

    private companion object {
        /** 실패 원인에 담을 압축 파일 이름. */
        const val ARCHIVE = "a.zip"
    }
}
