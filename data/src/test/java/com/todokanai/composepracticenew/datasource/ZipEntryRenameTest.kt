package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ZipEntryRenameTest {

    @Test
    fun `안쪽 폴더의 파일은 그 이름 자리만 바꾼다`() {
        val changes = planned(entries("dir/", "dir/a.txt", "dir/b.txt"), listOf("dir"), ArchiveEntryKey.Item(1), "c.txt")

        assertEquals(mapOf("dir/a.txt" to "dir/c.txt"), changes)
    }

    @Test
    fun `폴더 항목이 없는 폴더는 아래 항목마다 앞부분을 바꾼다`() {
        val changes = planned(entries("dir/x.txt", "dir/sub/y.txt", "other.txt"), emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(mapOf("dir/x.txt" to "new/x.txt", "dir/sub/y.txt" to "new/sub/y.txt"), changes)
    }

    @Test
    fun `폴더 항목이 있는 폴더는 폴더 항목과 아래 항목을 함께 바꾼다`() {
        val changes = planned(entries("dir/", "dir/x.txt"), emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(mapOf("dir/" to "new/", "dir/x.txt" to "new/x.txt"), changes)
    }

    @Test
    fun `원래 이름의 빈 자리와 점은 그대로 두고 이름 자리만 바꾼다`() {
        val changes = planned(entries("./dir//a.txt"), listOf("dir"), ArchiveEntryKey.Item(0), "b.txt")

        assertEquals(mapOf("./dir//a.txt" to "./dir//b.txt"), changes)
    }

    @Test
    fun `새 이름이 지금 이름과 같으면 바꿀 것이 없다`() {
        assertEquals(emptyMap<String, String?>(), planned(entries("a.txt"), emptyList(), ArchiveEntryKey.Item(0), "a.txt"))
    }

    @Test
    fun `고르지 않은 항목의 이름이 고른 항목의 이름으로 시작해도 고른 항목만 바꾼다`() {
        val changes = planned(entries("a.txt", "a.txt.bak"), emptyList(), ArchiveEntryKey.Item(0), "b.txt")

        assertEquals(mapOf("a.txt" to "b.txt"), changes)
    }

    @Test
    fun `이름이 같은 항목 중 하나만 골라도 고른 항목만 바꾼다`() {
        val result = planOf(entries("a.txt", "a.txt"), emptyList(), ArchiveEntryKey.Item(1), "b.txt")

        assertEquals(listOf(ZipEntryEdit.Keep, ZipEntryEdit.Rename("b.txt")), (result as IoResult.Success).value.edits)
    }

    @Test
    fun `같은 이름의 파일이 있으면 덮어쓸 때만 그 파일을 지우고 바꾼다`() {
        val entries = entries("a.txt", "b.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.NameTaken("b.txt")), planOf(entries, emptyList(), ArchiveEntryKey.Item(0), "b.txt"))
        val changes = planned(entries, emptyList(), ArchiveEntryKey.Item(0), "b.txt", onNameTaken = OnNameTaken.OVERWRITE)
        assertEquals(mapOf("b.txt" to null, "a.txt" to "b.txt"), changes)
    }

    @Test
    fun `같은 이름의 폴더로 합치면 겹치는 파일만 지우고 나머지는 둔다`() {
        val changes = planned(entries("x/1.txt", "x/2.txt", "y/1.txt", "y/3.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(mapOf("y/1.txt" to null, "x/1.txt" to "y/1.txt", "x/2.txt" to "y/2.txt"), changes)
    }

    @Test
    fun `한쪽 폴더에만 폴더 항목이 있으면 합친다`() {
        val selectedHeader = planned(entries("x/", "x/1.txt", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)
        val existingHeader = planned(entries("x/1.txt", "y/", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(mapOf("x/" to "y/", "x/1.txt" to "y/1.txt"), selectedHeader)
        assertEquals(mapOf("x/1.txt" to "y/1.txt"), existingHeader)
    }

    @Test
    fun `두 폴더 모두 폴더 항목이 있으면 아래 항목을 옮기고 고른 쪽 폴더 항목을 지운다`() {
        val top = planned(entries("x/", "x/1.txt", "y/", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)
        val nested = planned(entries("x/sub/", "x/sub/1.txt", "y/sub/", "y/sub/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(mapOf("x/1.txt" to "y/1.txt", "x/" to null), top)
        assertEquals(mapOf("x/sub/1.txt" to "y/sub/1.txt", "x/sub/" to null), nested)
    }

    @Test
    fun `겹치는 폴더 항목 위의 고른 폴더 항목은 이름을 바꾼다`() {
        val changes = planned(entries("x/", "x/sub/", "x/sub/1.txt", "x/sub/deep/", "y/sub/"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(
            mapOf("x/sub/1.txt" to "y/sub/1.txt", "x/sub/deep/" to "y/sub/deep/", "x/sub/" to null, "x/" to "y/"),
            changes
        )
    }

    @Test
    fun `이름이 겹치는 폴더 항목의 앞부분인 고른 파일도 이름을 바꾼다`() {
        val changes = planned(entries("x/", "x/s", "x/sub/", "x/sub/a.txt", "y/", "y/sub/"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(
            mapOf("x/sub/a.txt" to "y/sub/a.txt", "x/sub/" to null, "x/s" to "y/s", "x/" to null),
            changes
        )
    }

    @Test
    fun `고른 쪽 폴더 항목을 지워도 그 이름으로 시작하는 고르지 않은 항목은 그대로 둔다`() {
        val changes = planned(entries("x/", "x/1.txt", "y/", "x/../z.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(mapOf("x/" to null, "x/1.txt" to "y/1.txt"), changes)
    }

    @Test
    fun `이름에 상위 폴더 자리가 든 폴더 항목도 실제 자리로 합친다`() {
        val changes = planned(entries("x/", "x/a/b", "x/a/b/../", "y/", "y/a/"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(mapOf("x/" to null, "x/a/b" to "y/a/b", "x/a/b/../" to null), changes)
    }

    @Test
    fun `덮어쓰기나 합치기에 링크가 끼면 실패하고 겹치지 않으면 링크도 옮긴다`() {
        val linkOverFile = planOf(listOf(link("l"), file("b")), emptyList(), ArchiveEntryKey.Item(0), "b", onNameTaken = OnNameTaken.OVERWRITE)
        val linkInMergedFolder = planOf(listOf(file("x/1.txt"), link("x/l"), file("y/2.txt")), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)
        val linkAlone = planned(listOf(link("l")), emptyList(), ArchiveEntryKey.Item(0), "m")

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("b")), linkOverFile)
        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("y/l")), linkInMergedFolder)
        assertEquals(mapOf("l" to "m"), linkAlone)
    }

    @Test
    fun `실패 자리는 새 이름부터의 경로로 알린다`() {
        val result = planOf(entries("top/x/c", "top/y/c/d.txt"), listOf("top"), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.ItemFailed(FailureReason.KindConflict("y/c")), result)
    }

    @Test
    fun `파일과 폴더가 같은 자리에 놓이게 되면 실패한다`() {
        val fileOverFolder = planOf(entries("a.txt", "b/c.txt"), emptyList(), ArchiveEntryKey.Item(0), "b", onNameTaken = OnNameTaken.OVERWRITE)
        val mergedFileOverFolder = planOf(entries("x/c", "y/c/d.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", onNameTaken = OnNameTaken.OVERWRITE)

        assertEquals(IoResult.ItemFailed(FailureReason.KindConflict("b")), fileOverFolder)
        assertEquals(IoResult.ItemFailed(FailureReason.KindConflict("y/c")), mergedFileOverFolder)
    }

    @Test
    fun `UTF-8로 표시하지 않은 항목에는 ASCII 밖의 이름을 넣지 않는다`() {
        val unflagged = listOf(ZipRenameEntry(entryInfo("a.txt"), isUtf8Name = false))

        assertEquals(
            IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(ARCHIVE)),
            planOf(unflagged, emptyList(), ArchiveEntryKey.Item(0), "가.txt")
        )
        assertEquals(mapOf("a.txt" to "b.txt"), planned(unflagged, emptyList(), ArchiveEntryKey.Item(0), "b.txt"))
        assertEquals(mapOf("a.txt" to "가.txt"), planned(entries("a.txt"), emptyList(), ArchiveEntryKey.Item(0), "가.txt"))
    }

    @Test
    fun `바꾼 경로가 ZIP 경로 길이 한도를 넘으면 실패한다`() {
        val longName = "n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES)

        val result = planOf(entries("dir/a.txt"), listOf("dir"), ArchiveEntryKey.Item(0), longName)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong("dir/$longName", ZIP_ENTRY_PATH_LIMIT_BYTES)), result)
    }

    @Test
    fun `바꾼 경로가 한도를 넘는 항목이 여럿이면 압축 파일에 먼저 든 항목으로 실패한다`() {
        val longName = "n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES)
        val entries = List(33) { file(if (it == 17 || it == 32) "dir/$it.txt" else "$it.txt") }

        val result = planOf(entries, emptyList(), ArchiveEntryKey.Folder("dir"), longName)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong("$longName/17.txt", ZIP_ENTRY_PATH_LIMIT_BYTES)), result)
    }

    private fun file(path: String) = ZipRenameEntry(entryInfo(path), isUtf8Name = true)

    private fun link(path: String) = ZipRenameEntry(entryInfo(path, ArchiveEntryKind.LINK), isUtf8Name = true)

    private fun entries(vararg paths: String) = paths.map { ZipRenameEntry(entryInfo(it), isUtf8Name = true) }

    private fun planOf(entries: List<ZipRenameEntry>, folderNames: List<String>, key: ArchiveEntryKey.Placed, newName: String, onNameTaken: OnNameTaken = OnNameTaken.FAIL) =
        runBlocking { zipRenamePlanOf(entries, ArchiveFolderPath(folderNames), key, newName, onNameTaken, ARCHIVE) }

    private fun planned(entries: List<ZipRenameEntry>, folderNames: List<String>, key: ArchiveEntryKey.Placed, newName: String, onNameTaken: OnNameTaken = OnNameTaken.FAIL): Map<String, String?> {
        val result = planOf(entries, folderNames, key, newName, onNameTaken)
        return (result as? IoResult.Success)?.value?.changesOf(entries.map { it.info.path }) ?: throw AssertionError("계획을 정하지 못함: $result")
    }

    private companion object {
        const val ARCHIVE = "a.zip"
    }
}
