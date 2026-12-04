package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [zipRenamePlanOf]가 zip4j의 이름 기준 고치기가 고른 항목에만 미치는 계획을 정하고 그럴 수 없으면 실패하는지, [isolatedResultOf]가 zip4j와 같은 결과를 구하는지 검증하는 단위 테스트. */
class ZipEntryRenameTest {

    @Test
    fun `안쪽 폴더의 파일은 그 이름 자리만 바꾼다`() {
        val plan = planned(entries("dir/", "dir/a.txt", "dir/b.txt"), listOf("dir"), ArchiveEntryKey.Item(1), "c.txt")

        assertEquals(listOf(rename("dir/a.txt" to "dir/c.txt")), plan.steps)
    }

    @Test
    fun `폴더 항목이 없는 폴더는 아래 항목마다 앞부분을 바꾼다`() {
        val plan = planned(entries("dir/x.txt", "dir/sub/y.txt", "other.txt"), emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(listOf(rename("dir/x.txt" to "new/x.txt", "dir/sub/y.txt" to "new/sub/y.txt")), plan.steps)
    }

    @Test
    fun `폴더 항목이 있는 폴더는 폴더 항목과 아래 항목을 함께 바꾼다`() {
        val plan = planned(entries("dir/", "dir/x.txt"), emptyList(), ArchiveEntryKey.Folder("dir"), "new")

        assertEquals(listOf(rename("dir/" to "new/", "dir/x.txt" to "new/x.txt")), plan.steps)
    }

    @Test
    fun `원래 이름의 빈 자리와 점은 그대로 두고 이름 자리만 바꾼다`() {
        val plan = planned(entries("./dir//a.txt"), listOf("dir"), ArchiveEntryKey.Item(0), "b.txt")

        assertEquals(listOf(rename("./dir//a.txt" to "./dir//b.txt")), plan.steps)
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
        assertEquals(listOf(remove("b.txt"), rename("a.txt" to "b.txt")), plan.steps)
    }

    @Test
    fun `같은 이름의 폴더로 합치면 겹치는 파일만 지우고 나머지는 둔다`() {
        val plan = planned(entries("x/1.txt", "x/2.txt", "y/1.txt", "y/3.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(listOf(remove("y/1.txt"), rename("x/1.txt" to "y/1.txt", "x/2.txt" to "y/2.txt")), plan.steps)
    }

    @Test
    fun `한쪽 폴더에만 폴더 항목이 있으면 합친다`() {
        val selectedHeader = planned(entries("x/", "x/1.txt", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)
        val existingHeader = planned(entries("x/1.txt", "y/", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(listOf(rename("x/" to "y/", "x/1.txt" to "y/1.txt")), selectedHeader.steps)
        assertEquals(listOf(rename("x/1.txt" to "y/1.txt")), existingHeader.steps)
    }

    @Test
    fun `두 폴더 모두 폴더 항목이 있으면 아래 항목을 옮긴 뒤 고른 쪽 폴더 항목을 지운다`() {
        val top = planned(entries("x/", "x/1.txt", "y/", "y/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)
        val nested = planned(entries("x/sub/", "x/sub/1.txt", "y/sub/", "y/sub/2.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(listOf(rename("x/1.txt" to "y/1.txt"), remove("x/")), top.steps)
        assertEquals(listOf(rename("x/sub/1.txt" to "y/sub/1.txt"), remove("x/sub/")), nested.steps)
    }

    @Test
    fun `겹치는 폴더 항목 위의 고른 폴더 항목은 그 아래를 다 처리한 뒤 이름을 바꾼다`() {
        val plan = planned(entries("x/", "x/sub/", "x/sub/1.txt", "x/sub/deep/", "y/sub/"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(
            listOf(rename("x/sub/1.txt" to "y/sub/1.txt", "x/sub/deep/" to "y/sub/deep/"), remove("x/sub/"), rename("x/" to "y/")),
            plan.steps
        )
    }

    @Test
    fun `이름이 겹치는 폴더 항목의 앞부분인 고른 파일은 그 폴더 항목을 처리한 뒤 이름을 바꾼다`() {
        val plan = planned(entries("x/", "x/s", "x/sub/", "x/sub/a.txt", "y/", "y/sub/"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(
            listOf(rename("x/sub/a.txt" to "y/sub/a.txt"), remove("x/sub/"), rename("x/s" to "y/s"), remove("x/")),
            plan.steps
        )
    }

    @Test
    fun `합칠 폴더 항목보다 얕은 자리에서 그 이름의 앞부분인 고른 파일은 자기 자리에서 이름을 바꾼다`() {
        val plan = planned(
            entries("x/", "x/s", "x/sub/", "x/sub/deep/", "x/sub/deep/a.txt", "y/", "y/sub/deep/"),
            emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true
        )

        assertEquals(
            listOf(
                rename("x/sub/deep/a.txt" to "y/sub/deep/a.txt"),
                remove("x/sub/deep/"),
                rename("x/s" to "y/s", "x/sub/" to "y/sub/"),
                remove("x/"),
            ),
            plan.steps
        )
    }

    @Test
    fun `고른 쪽 폴더 항목을 지우면 고르지 않은 항목도 지워지는 이름이면 실패한다`() {
        val result = planOf(entries("x/", "x/1.txt", "y/", "x/../z.txt"), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntriesNotIsolable(ARCHIVE)), result)
    }

    @Test
    fun `덮어쓰기나 합치기에 링크가 끼면 실패하고 겹치지 않으면 링크도 옮긴다`() {
        val linkOverFile = planOf(listOf(link("l"), file("b")), emptyList(), ArchiveEntryKey.Item(0), "b", overwrite = true)
        val linkInMergedFolder = planOf(listOf(file("x/1.txt"), link("x/l"), file("y/2.txt")), emptyList(), ArchiveEntryKey.Folder("x"), "y", overwrite = true)
        val linkAlone = planned(listOf(link("l")), emptyList(), ArchiveEntryKey.Item(0), "m")

        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("b")), linkOverFile)
        assertEquals(IoResult.ItemFailed(FailureReason.UnsupportedLink("y/l")), linkInMergedFolder)
        assertEquals(listOf(rename("l" to "m")), linkAlone.steps)
    }

    @Test
    fun `실패 자리는 새 이름부터의 경로로 알린다`() {
        val result = planOf(entries("top/x/c", "top/y/c/d.txt"), listOf("top"), ArchiveEntryKey.Folder("x"), "y", overwrite = true)

        assertEquals(IoResult.ItemFailed(FailureReason.KindConflict("y/c")), result)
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
        assertEquals(listOf(rename("a.txt" to "b.txt")), planned(unflagged, emptyList(), ArchiveEntryKey.Item(0), "b.txt").steps)
        assertEquals(listOf(rename("a.txt" to "가.txt")), planned(entries("a.txt"), emptyList(), ArchiveEntryKey.Item(0), "가.txt").steps)
    }

    @Test
    fun `바꾼 경로가 ZIP 경로 길이 한도를 넘으면 실패한다`() {
        val longName = "n".repeat(ZIP_ENTRY_PATH_LIMIT_BYTES)

        val result = planOf(entries("dir/a.txt"), listOf("dir"), ArchiveEntryKey.Item(0), longName)

        assertEquals(IoResult.ItemFailed(FailureReason.ArchiveEntryPathTooLong("dir/$longName", ZIP_ENTRY_PATH_LIMIT_BYTES)), result)
    }

    @Test
    fun `미리 계산은 zip4j처럼 지금 있는 항목의 이름이 아닌 키를 쓰지 않는다`() {
        val infos = listOf(info("x/a.txt"), info("x/b.txt"))

        assertEquals(listOf("x/a.txt", "x/b.txt"), isolatedResultOf(listOf(rename("x/" to "y/")), infos))
        assertEquals(listOf("x/a.txt", "x/b.txt"), isolatedResultOf(listOf(remove("x/")), infos))
    }

    @Test
    fun `앞 단계에서 지운 이름은 뒤 단계의 키로 쓰지 않는다`() {
        val infos = listOf(info("x/a"), info("x/ab.txt"))

        assertEquals(listOf(null, "x/ab.txt"), isolatedResultOf(listOf(remove("x/a"), rename("x/a" to "y/a")), infos))
    }

    @Test
    fun `미리 계산은 zip4j처럼 구분자를 바꾼 이름으로 찾은 항목이 폴더면 새 이름에 구분자를 붙이고 원래 키로 고른다`() {
        val infos = listOf(info("x\\", ArchiveEntryKind.FOLDER), info("x/a"))

        assertEquals(listOf("x\\", "y/a"), isolatedResultOf(listOf(rename("x/" to "y")), infos))
    }

    @Test
    fun `미리 계산은 zip4j처럼 이름이 같은 항목이 여럿이면 첫 항목의 종류로 새 이름에 구분자를 붙일지 정한다`() {
        val fileFirst = listOf(info("d", ArchiveEntryKind.FILE), info("d", ArchiveEntryKind.FOLDER))
        val folderFirst = fileFirst.reversed()

        assertEquals(listOf("e", "e"), isolatedResultOf(listOf(rename("d" to "e")), fileFirst))
        assertEquals(listOf("e/", "e/"), isolatedResultOf(listOf(rename("d" to "e")), folderFirst))
    }

    /** 지우기 단계. */
    private fun remove(vararg names: String) = ZipEditStep.Remove(names.toList())

    /** 이름 바꾸기 단계. */
    private fun rename(vararg names: Pair<String, String>) = ZipEditStep.Rename(names.toMap())

    /** UTF-8로 표시한 파일 항목. */
    private fun file(path: String) = ZipRenameEntry(info(path), isUtf8Name = true)

    /** UTF-8로 표시한 링크 항목. */
    private fun link(path: String) = ZipRenameEntry(ArchiveEntryInfo(path, ArchiveEntryKind.LINK, size = 1, lastModifiedMillis = 0, isEncrypted = false), isUtf8Name = true)

    /** [paths]를 UTF-8로 표시한 항목들로 만든다. '/'로 끝나면 폴더다. */
    private fun entries(vararg paths: String) = paths.map { ZipRenameEntry(info(it), isUtf8Name = true) }

    /** [path]의 목록 정보. '/'로 끝나면 폴더다. */
    private fun info(path: String) = info(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE)

    /** 종류가 [kind]인 [path]의 목록 정보. */
    private fun info(path: String, kind: ArchiveEntryKind) = ArchiveEntryInfo(path, kind, size = 1, lastModifiedMillis = 0, isEncrypted = false)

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
