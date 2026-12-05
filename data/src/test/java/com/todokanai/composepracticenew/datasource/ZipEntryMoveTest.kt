package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** [zipMovePlanOf]가 고른 항목을 다른 폴더로 옮기는 계획을 정하고, 겹친 자리를 묻고, 그럴 수 없으면 실패하는지 검증하는 단위 테스트. */
class ZipEntryMoveTest {

    /** 받은 질문(받은 순서). */
    private val asked = mutableListOf<WriteConflict>()

    @Test
    fun `루트의 파일을 안쪽 폴더로 옮긴다`() {
        val plan = planned(entries("a.txt", "dir/"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir"))

        assertEquals(listOf(rename("a.txt" to "dir/a.txt")), plan.steps)
    }

    @Test
    fun `안쪽 폴더의 파일을 루트로 옮긴다`() {
        val plan = planned(entries("dir/", "dir/a.txt"), listOf("dir"), setOf(ArchiveEntryKey.Item(1)), emptyList())

        assertEquals(listOf(rename("dir/a.txt" to "a.txt")), plan.steps)
    }

    @Test
    fun `폴더는 폴더 항목과 아래 항목을 함께 옮긴다`() {
        val plan = planned(entries("x/", "x/y.txt", "dir/"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir"))

        assertEquals(listOf(rename("x/" to "dir/x/", "x/y.txt" to "dir/x/y.txt")), plan.steps)
    }

    @Test
    fun `원래 이름의 고른 폴더까지의 앞부분만 바꾸고 그 뒤 글자는 그대로 둔다`() {
        val plan = planned(entries("./dir//a.txt", "other/"), listOf("dir"), setOf(ArchiveEntryKey.Item(0)), listOf("other"))

        assertEquals(listOf(rename("./dir//a.txt" to "other/a.txt")), plan.steps)
    }

    @Test
    fun `파일끼리 겹치면 묻고 덮어쓰기면 기존 파일을 지우고 옮긴다`() {
        val plan = planned(entries("a.txt", "dir/a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.PROCEED }

        assertEquals(listOf(WriteConflict("a.txt", "$ARCHIVE/dir", WriteConflictKind.FILE)), asked)
        assertEquals(listOf(removeStep("dir/a.txt"), rename("a.txt" to "dir/a.txt")), plan.steps)
    }

    @Test
    fun `건너뛴 파일은 원래 자리에 두고 나머지만 옮긴다`() {
        val plan = planned(entries("a.txt", "b.txt", "dir/a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Item(1)), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(listOf(rename("b.txt" to "dir/b.txt")), plan.steps)
    }

    @Test
    fun `모두 건너뛰면 바꿀 것이 없다`() {
        assertTrue(planned(entries("a.txt", "dir/a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.SKIP }.isEmpty)
    }

    @Test
    fun `폴더끼리는 묻지 않고 합치며 옮기는 쪽 폴더 항목을 지운다`() {
        val plan = planned(entries("x/", "x/a.txt", "dir/x/", "dir/x/b.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir"))

        assertEquals(emptyList<WriteConflict>(), asked)
        assertEquals(listOf(rename("x/a.txt" to "dir/x/a.txt"), removeStep("x/")), plan.steps)
    }

    @Test
    fun `종류가 엇갈리면 건너뛰기만 묻고 원래 자리에 둔다`() {
        val plan = planned(entries("a", "dir/a/", "dir/a/z"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.PROCEED }

        assertEquals(listOf(WriteConflict("a", "$ARCHIVE/dir", WriteConflictKind.TYPE_MISMATCH)), asked)
        assertTrue(plan.isEmpty)
    }

    @Test
    fun `건너뛴 항목 위의 폴더 항목은 원래 자리에 남긴다`() {
        val plan = planned(entries("x/", "x/a.txt", "x/b.txt", "dir/x/a.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("a.txt", "$ARCHIVE/dir/x", WriteConflictKind.FILE)), asked)
        assertEquals(listOf(rename("x/b.txt" to "dir/x/b.txt")), plan.steps)
    }

    @Test
    fun `합치는 폴더 안의 항목을 건너뛰면 옮기는 쪽 폴더 항목을 지우지 않는다`() {
        val plan = planned(entries("x/", "x/a.txt", "x/b.txt", "dir/x/", "dir/x/a.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("a.txt", "$ARCHIVE/dir/x", WriteConflictKind.FILE)), asked)
        assertEquals(listOf(rename("x/b.txt" to "dir/x/b.txt")), plan.steps)
    }

    @Test
    fun `합치는 폴더에 링크가 끼면 실패한다`() {
        val result = planOf(listOf(file("x/"), link("x/l"), file("dir/x/")), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir"))

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("x/l")), result)
    }

    @Test
    fun `UTF-8 표시가 없는 항목을 ASCII 밖의 이름을 가진 폴더로 옮기면 실패한다`() {
        val entries = listOf(ZipRenameEntry(entryInfo("a.txt"), isUtf8Name = false), file("폴더/"))

        val result = planOf(entries, emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("폴더"))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(ARCHIVE)), result)
    }

    @Test
    fun `고르지 않은 항목의 이름이 고른 항목의 이름으로 시작하면 실패한다`() {
        val result = planOf(entries("a.txt", "a.txt.bak", "dir/"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir"))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    @Test
    fun `고른 폴더 안이나 고른 항목이 있는 폴더로 옮기려 하면 구현 오류다`() {
        val entries = entries("x/", "x/sub/")

        assertThrows(IllegalArgumentException::class.java) { planOf(entries, emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("x", "sub")) }
        assertThrows(IllegalArgumentException::class.java) { planOf(entries, emptyList(), setOf(ArchiveEntryKey.Folder("x")), emptyList()) }
    }

    /** 이름 바꾸기 단계. */
    private fun rename(vararg names: Pair<String, String>) = ZipEditStep.Rename(names.toMap())

    /** UTF-8로 표시한 항목. '/'로 끝나면 폴더다. */
    private fun file(path: String) = ZipRenameEntry(entryInfo(path), isUtf8Name = true)

    /** UTF-8로 표시한 링크 항목. */
    private fun link(path: String) = ZipRenameEntry(entryInfo(path, ArchiveEntryKind.LINK), isUtf8Name = true)

    /** [paths]를 UTF-8로 표시한 항목들로 만든다. '/'로 끝나면 폴더다. */
    private fun entries(vararg paths: String) = paths.map(::file)

    /** 계획을 정한다. 질문은 [asked]에 남기고 [answer]로 답한다. */
    private fun planOf(
        entries: List<ZipRenameEntry>,
        folderNames: List<String>,
        keys: Set<ArchiveEntryKey>,
        destination: List<String>,
        answer: (WriteConflict) -> ConflictChoice = { throw AssertionError("묻지 않아야 함: $it") },
    ) = zipMovePlanOf(entries, folderNames, keys, destination, ARCHIVE) { conflict -> asked += conflict; answer(conflict) }

    /** 계획을 정하고, 성공했으면 그 계획을 돌려준다. */
    private fun planned(
        entries: List<ZipRenameEntry>,
        folderNames: List<String>,
        keys: Set<ArchiveEntryKey>,
        destination: List<String>,
        answer: (WriteConflict) -> ConflictChoice = { throw AssertionError("묻지 않아야 함: $it") },
    ): ZipEditPlan {
        val result = planOf(entries, folderNames, keys, destination, answer)
        return (result as? IoResult.Success)?.value ?: throw AssertionError("계획을 정하지 못함: $result")
    }

    private companion object {
        /** 질문과 실패 원인에 담을 압축 파일 이름. */
        const val ARCHIVE = "a.zip"
    }
}
