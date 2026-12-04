package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [zipRenamePlanOf]가 zip4j의 이름 기준 고치기가 고른 항목에만 미치는 계획을 정하고, 그럴 수 없으면 실패하는지 검증하는 단위 테스트. */
class ZipEntryRenameTest {

    @Test
    fun `안쪽 폴더의 파일은 그 이름 자리만 바꾼다`() {
        val plan = planned(entries("dir/", "dir/a.txt", "dir/b.txt"), listOf("dir"), ArchiveEntryKey.Item(1), "c.txt")

        assertEquals(emptyList<String>(), plan.removals)
        assertEquals(mapOf("dir/a.txt" to "dir/c.txt"), plan.renames)
    }

    @Test
    fun `폴더 항목이 없는 폴더는 아래 항목마다 앞부분을 바꾼다`() {
        val plan = planned(entries("dir/x.txt", "dir/sub/y.txt", "other.txt"), emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(mapOf("dir/x.txt" to "new/x.txt", "dir/sub/y.txt" to "new/sub/y.txt"), plan.renames)
    }

    @Test
    fun `폴더 항목이 있는 폴더는 폴더 항목과 아래 항목을 함께 바꾼다`() {
        val plan = planned(entries("dir/", "dir/x.txt"), emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(mapOf("dir/" to "new/", "dir/x.txt" to "new/x.txt"), plan.renames)
    }

    @Test
    fun `원래 이름의 빈 자리와 점은 그대로 두고 이름 자리만 바꾼다`() {
        val plan = planned(entries("./dir//a.txt"), listOf("dir"), ArchiveEntryKey.Item(0), "b.txt")

        assertEquals(mapOf("./dir//a.txt" to "./dir//b.txt"), plan.renames)
    }

    @Test
    fun `새 이름이 지금 이름과 같으면 바꿀 것이 없다`() {
        assertTrue(planned(entries("a.txt"), emptyList(), ArchiveEntryKey.Item(0), "a.txt").isEmpty)
    }

    @Test
    fun `고르지 않은 항목의 이름이 고른 항목의 이름으로 시작하면 실패한다`() {
        val result = planOf(entries("a.txt", "a.txt.bak"), emptyList(), ArchiveEntryKey.Item(0), "b.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    @Test
    fun `이름이 같은 항목 중 하나만 고르면 실패한다`() {
        val result = planOf(entries("a.txt", "a.txt"), emptyList(), ArchiveEntryKey.Item(0), "b.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    @Test
    fun `같은 이름의 파일이 있으면 덮어쓸 때만 그 파일을 지우고 바꾼다`() {
        val entries = entries("a.txt", "b.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.NameTaken("b.txt")), planOf(entries, emptyList(), ArchiveEntryKey.Item(0), "b.txt"))
        val plan = planned(entries, emptyList(), ArchiveEntryKey.Item(0), "b.txt", overwrite = true)
        assertEquals(listOf("b.txt"), plan.removals)
        assertEquals(mapOf("a.txt" to "b.txt"), plan.renames)
    }

    @Test
    fun `같은 이름의 폴더로 합치면 겹치는 파일만 지우고 나머지는 둔다`() {
        val plan = planned(entries("x/1.txt", "x/2.txt", "y/1.txt", "y/3.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(listOf("y/1.txt"), plan.removals)
        assertEquals(mapOf("x/1.txt" to "y/1.txt", "x/2.txt" to "y/2.txt"), plan.renames)
    }

    @Test
    fun `한쪽 폴더에만 폴더 항목이 있으면 합친다`() {
        val selectedHeader = planned(entries("x/", "x/1.txt", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)
        val existingHeader = planned(entries("x/1.txt", "y/", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(mapOf("x/" to "y/", "x/1.txt" to "y/1.txt"), selectedHeader.renames)
        assertEquals(mapOf("x/1.txt" to "y/1.txt"), existingHeader.renames)
    }

    @Test
    fun `두 폴더 모두 폴더 항목이 있으면 합치지 않고 실패한다`() {
        val top = planOf(entries("x/", "x/1.txt", "y/", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)
        val nested = planOf(entries("x/sub/", "x/sub/1.txt", "y/sub/", "y/sub/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveFolderEntriesCollide("y")), top)
        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveFolderEntriesCollide("y/sub")), nested)
    }

    @Test
    fun `파일과 폴더가 같은 자리에 놓이게 되면 실패한다`() {
        val fileOverFolder = planOf(entries("a.txt", "b/c.txt"), emptyList(), ArchiveEntryKey.Item(0), "b", overwrite = true)
        val mergedFileOverFolder = planOf(entries("x/c", "y/c/d.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.KindConflict("b")), fileOverFolder)
        assertEquals(IoResult.ItemFailed(FailureReason.KindConflict("y/c")), mergedFileOverFolder)
    }

    @Test
    fun `UTF-8로 표시하지 않은 항목에는 ASCII 밖의 이름을 넣지 않는다`() {
        val unflagged = listOf(ZipRenameEntry(info("a.txt"), isUtf8Name = false))

        assertEquals(
            IoResult.ItemFailed(FailureReason.ArchiveEntryNameEncodingUnsupported(ARCHIVE)),
            planOf(unflagged, emptyList(), ArchiveEntryKey.Item(0), "가.txt")
        )
        assertEquals(mapOf("a.txt" to "b.txt"), planned(unflagged, emptyList(), ArchiveEntryKey.Item(0), "b.txt").renames)
        assertEquals(mapOf("a.txt" to "가.txt"), planned(entries("a.txt"), emptyList(), ArchiveEntryKey.Item(0), "가.txt").renames)
    }

    @Test
    fun `바꾼 경로가 ZIP 경로 길이 한도를 넘으면 실패한다`() {
        val longName = "n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES)

        val result = planOf(entries("dir/a.txt"), listOf("dir"), ArchiveEntryKey.Item(0), longName)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong("dir/$longName", ZIP_ENTRY_PATH_LIMIT_BYTES)), result)
    }

    /** [paths]를 UTF-8로 표시한 항목들로 만든다. '/'로 끝나면 폴더다. */
    private fun entries(vararg paths: String) = paths.map { ZipRenameEntry(info(it), isUtf8Name = true) }

    /** [path]의 목록 정보. '/'로 끝나면 폴더다. */
    private fun info(path: String) =
        ArchiveEntryInfo(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE, size = 1, lastModifiedMillis = 0, isEncrypted = false)

    /** 계획을 정한다. */
    private fun planOf(entries: List<ZipRenameEntry>, folderNames: List<String>, key: ArchiveEntryKey, newName: String, overwrite: Boolean = false) =
        zipRenamePlanOf(entries, folderNames, key, newName, overwrite, ARCHIVE)

    /** 계획을 정하고, 성공했으면 그 계획을 돌려준다. */
    private fun planned(entries: List<ZipRenameEntry>, folderNames: List<String>, key: ArchiveEntryKey, newName: String, overwrite: Boolean = false): ZipRenamePlan {
        val result = planOf(entries, folderNames, key, newName, overwrite)
        return (result as? IoResult.Success)?.value ?: throw AssertionError("계획을 정하지 못함: $result")
    }

    private companion object {
        /** 실패 원인에 담을 압축 파일 이름. */
        const val ARCHIVE = "a.zip"
    }
}
