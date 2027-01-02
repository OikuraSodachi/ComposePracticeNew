package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ZipEntryMoveTest {

    private val asked = mutableListOf<WriteConflict>()

    @Test
    fun `루트의 파일을 안쪽 폴더로 옮긴다`() {
        val changes = planned(entries("a.txt", "dir/"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir"))

        assertEquals(mapOf("a.txt" to "dir/a.txt"), changes)
    }

    @Test
    fun `안쪽 폴더의 파일을 루트로 옮긴다`() {
        val changes = planned(entries("dir/", "dir/a.txt"), listOf("dir"), setOf(ArchiveEntryKey.Item(1)), emptyList())

        assertEquals(mapOf("dir/a.txt" to "a.txt"), changes)
    }

    @Test
    fun `폴더는 폴더 항목과 아래 항목을 함께 옮긴다`() {
        val changes = planned(entries("x/", "x/y.txt", "dir/"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir"))

        assertEquals(mapOf("x/" to "dir/x/", "x/y.txt" to "dir/x/y.txt"), changes)
    }

    @Test
    fun `원래 이름의 고른 폴더까지의 앞부분만 바꾸고 그 뒤 글자는 그대로 둔다`() {
        val changes = planned(entries("./dir//a.txt", "other/"), listOf("dir"), setOf(ArchiveEntryKey.Item(0)), listOf("other"))

        assertEquals(mapOf("./dir//a.txt" to "other/a.txt"), changes)
    }

    @Test
    fun `파일끼리 겹치면 묻고 덮어쓰기면 기존 파일을 지우고 옮긴다`() {
        val changes = planned(entries("a.txt", "dir/a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.PROCEED }

        assertEquals(listOf(WriteConflict("a.txt", "$ARCHIVE/dir", WriteConflictKind.File)), asked)
        assertEquals(mapOf("dir/a.txt" to null, "a.txt" to "dir/a.txt"), changes)
    }

    @Test
    fun `건너뛴 파일은 원래 자리에 두고 나머지만 옮긴다`() {
        val changes = planned(entries("a.txt", "b.txt", "dir/a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Item(1)), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(mapOf("b.txt" to "dir/b.txt"), changes)
    }

    @Test
    fun `모두 건너뛰면 바꿀 것이 없다`() {
        assertEquals(emptyMap<String, String?>(), planned(entries("a.txt", "dir/a.txt"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.SKIP })
    }

    @Test
    fun `폴더끼리는 묻지 않고 합치며 옮기는 쪽 폴더 항목을 지운다`() {
        val changes = planned(entries("x/", "x/a.txt", "dir/x/", "dir/x/b.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir"))

        assertEquals(emptyList<WriteConflict>(), asked)
        assertEquals(mapOf("x/a.txt" to "dir/x/a.txt", "x/" to null), changes)
    }

    @Test
    fun `종류가 엇갈리면 건너뛰기만 묻고 원래 자리에 둔다`() {
        val changes = planned(entries("a", "dir/a/", "dir/a/z"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir")) { ConflictChoice.PROCEED }

        assertEquals(listOf(WriteConflict("a", "$ARCHIVE/dir", WriteConflictKind.TypeMismatch)), asked)
        assertEquals(emptyMap<String, String?>(), changes)
    }

    @Test
    fun `건너뛴 항목 위의 폴더 항목은 원래 자리에 남긴다`() {
        val changes = planned(entries("x/", "x/a.txt", "x/b.txt", "dir/x/a.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("a.txt", "$ARCHIVE/dir/x", WriteConflictKind.File)), asked)
        assertEquals(mapOf("x/b.txt" to "dir/x/b.txt"), changes)
    }

    @Test
    fun `합치는 폴더 안의 항목을 건너뛰면 옮기는 쪽 폴더 항목을 지우지 않는다`() {
        val changes = planned(entries("x/", "x/a.txt", "x/b.txt", "dir/x/", "dir/x/a.txt"), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir")) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("a.txt", "$ARCHIVE/dir/x", WriteConflictKind.File)), asked)
        assertEquals(mapOf("x/b.txt" to "dir/x/b.txt"), changes)
    }

    @Test
    fun `합치는 폴더에 링크가 끼면 실패한다`() {
        val result = planOf(listOf(file("x/"), link("x/l"), file("dir/x/")), emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("dir"))

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("x/l")), result)
    }

    @Test
    fun `함께 옮기는 파일이 겹쳐도 겹치지 않는 링크와 링크가 든 폴더는 옮긴다`() {
        val changes = planned(
            listOf(link("l"), link("x/l"), file("a.txt"), file("dir/a.txt")),
            emptyList(),
            setOf(ArchiveEntryKey.Item(0), ArchiveEntryKey.Folder("x"), ArchiveEntryKey.Item(2)),
            listOf("dir"),
        ) { ConflictChoice.PROCEED }

        assertEquals(mapOf("l" to "dir/l", "x/l" to "dir/x/l", "a.txt" to "dir/a.txt", "dir/a.txt" to null), changes)
        assertEquals(1, asked.size)
    }

    @Test
    fun `건너뛰어 남은 항목의 폴더와 겹치는 자리로 옮겨 갈 링크는 실패한다`() {
        val result = planOf(
            listOf(file("b"), file("a/b"), link("a/a")),
            listOf("a"),
            setOf(ArchiveEntryKey.Item(1), ArchiveEntryKey.Item(2)),
            emptyList(),
        ) { ConflictChoice.SKIP }

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("a")), result)
    }

    @Test
    fun `UTF-8 표시가 없는 항목을 ASCII 밖의 이름을 가진 폴더로 옮기면 실패한다`() {
        val entries = listOf(ZipRenameEntry(entryInfo("a.txt"), isUtf8Name = false), file("폴더/"))

        val result = planOf(entries, emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("폴더"))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(ARCHIVE)), result)
    }

    @Test
    fun `고르지 않은 항목의 이름이 고른 항목의 이름으로 시작해도 고른 항목만 옮긴다`() {
        val changes = planned(entries("a.txt", "a.txt.bak", "dir/"), emptyList(), setOf(ArchiveEntryKey.Item(0)), listOf("dir"))

        assertEquals(mapOf("a.txt" to "dir/a.txt"), changes)
    }

    @Test
    fun `같은 이름으로 겹친 폴더를 위로 옮기면 합쳐지는 폴더 항목만 지우고 나머지는 한 단계씩 올린다`() {
        val changes = planned(entries("a/", "a/a/", "a/a/a/", "a/a/a/f", "a/a/f"), listOf("a"), setOf(ArchiveEntryKey.Folder("a")), emptyList())

        assertEquals(mapOf("a/a/" to null, "a/a/a/" to "a/a/", "a/a/a/f" to "a/a/f", "a/a/f" to "a/f"), changes)
    }

    @Test
    fun `건너뛰어 남은 파일의 자리로 옮겨 갈 파일도 묻고 건너뛰면 함께 남긴다`() {
        val changes = planned(entries("a/f", "a/a/f", "a/a/a/f"), listOf("a"), setOf(ArchiveEntryKey.Folder("a")), emptyList()) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("f", "$ARCHIVE/a", WriteConflictKind.File), WriteConflict("f", "$ARCHIVE/a/a", WriteConflictKind.File)), asked)
        assertEquals(emptyMap<String, String?>(), changes)
    }

    @Test
    fun `건너뛰어 남은 파일을 덮어쓰기로 고르면 남은 파일을 지우고 옮긴다`() {
        val changes = planned(entries("a/f", "a/a/f", "a/a/a/f"), listOf("a"), setOf(ArchiveEntryKey.Folder("a")), emptyList()) { if (asked.size == 1) ConflictChoice.SKIP else ConflictChoice.PROCEED }

        assertEquals(mapOf("a/a/f" to null, "a/a/a/f" to "a/a/f"), changes)
    }

    @Test
    fun `건너뛴 파일 때문에 남은 폴더 항목의 자리로 옮겨 갈 폴더 항목은 지운다`() {
        val changes = planned(entries("a/", "a/f", "a/a/", "a/a/f", "a/a/a/", "a/a/a/g"), listOf("a"), setOf(ArchiveEntryKey.Folder("a")), emptyList()) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("f", "$ARCHIVE/a", WriteConflictKind.File)), asked)
        assertEquals(mapOf("a/a/a/" to null, "a/a/a/g" to "a/a/g"), changes)
    }

    @Test
    fun `더 깊은 자리를 건너뛰어 남은 폴더의 자리로 옮겨 갈 파일도 종류 충돌로 묻는다`() {
        val changes = planned(entries("a/x/f", "a/a/x/f", "a/a/a"), listOf("a"), setOf(ArchiveEntryKey.Folder("a")), emptyList()) { ConflictChoice.SKIP }

        assertEquals(listOf(WriteConflict("f", "$ARCHIVE/a/x", WriteConflictKind.File), WriteConflict("a", "$ARCHIVE/a", WriteConflictKind.TypeMismatch)), asked)
        assertEquals(emptyMap<String, String?>(), changes)
    }

    @Test
    fun `고른 폴더 안이나 고른 항목이 있는 폴더로 옮기려 하면 구현 오류다`() {
        val entries = entries("x/", "x/sub/")

        assertThrows(IllegalArgumentException::class.java) { planOf(entries, emptyList(), setOf(ArchiveEntryKey.Folder("x")), listOf("x", "sub")) }
        assertThrows(IllegalArgumentException::class.java) { planOf(entries, emptyList(), setOf(ArchiveEntryKey.Folder("x")), emptyList()) }
    }

    @Test
    fun `옮긴 경로가 ZIP 경로 길이 한도를 넘는 항목이 여럿이면 압축 파일에 먼저 든 항목으로 실패한다`() {
        val longFolder = "n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES)
        val entries = List(33) { file(if (it == 17 || it == 32) "dir/$it.txt" else "$it.txt") }

        val result = planOf(entries, emptyList(), setOf(ArchiveEntryKey.Folder("dir")), listOf(longFolder))

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong("$longFolder/dir/17.txt", ZIP_ENTRY_PATH_LIMIT_BYTES)), result)
    }

    private fun file(path: String) = ZipRenameEntry(entryInfo(path), isUtf8Name = true)

    private fun link(path: String) = ZipRenameEntry(entryInfo(path, ArchiveEntryKind.LINK), isUtf8Name = true)

    private fun entries(vararg paths: String) = paths.map(::file)

    private fun planOf(
        entries: List<ZipRenameEntry>,
        folderNames: List<String>,
        keys: Set<ArchiveEntryKey.Placed>,
        destination: List<String>,
        answer: (WriteConflict) -> ConflictChoice = { throw AssertionError("묻지 않아야 함: $it") },
    ) = runBlocking { zipMovePlanOf(entries, ArchiveFolderPath(folderNames), keys, ArchiveFolderPath(destination), ARCHIVE) { conflict -> asked += conflict; answer(conflict) } }

    private fun planned(
        entries: List<ZipRenameEntry>,
        folderNames: List<String>,
        keys: Set<ArchiveEntryKey.Placed>,
        destination: List<String>,
        answer: (WriteConflict) -> ConflictChoice = { throw AssertionError("묻지 않아야 함: $it") },
    ): Map<String, String?> {
        val result = planOf(entries, folderNames, keys, destination, answer)
        return (result as? IoResult.Success)?.value?.changesOf(entries.map { it.info.path }) ?: throw AssertionError("계획을 정하지 못함: $result")
    }

    private companion object {
        const val ARCHIVE = "a.zip"
    }
}
