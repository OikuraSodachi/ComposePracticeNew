package com.todokanai.composepracticenew.compose.frag

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchiveFolderRowsTest {

    @Test
    fun `폴더 이름 목록의 마지막 이름으로 그 폴더의 행을 찾는다`() {
        val rows = archiveFolderRowsOf(rowsOf(file("a.txt", 0), folder("docs"), folder("img")))

        assertEquals(2, rows.indexOfFolder(arrayListOf("docs", "img")))
        assertNull(rows.indexOfFolder(arrayListOf("img", "a.txt")))
    }

    @Test
    fun `파일의 순번이 바뀌어도 같은 이름의 파일을 찾는다`() {
        val before = rowsOf(file("a.txt", 0), file("b.txt", 1), file("c.txt", 2))
        val identity = archiveFolderRowsOf(before).identityAt(archiveListKeyOf(before[1]))

        val after = archiveFolderRowsOf(rowsOf(file("b.txt", 0), file("c.txt", 1)))

        assertEquals(0, after.indexOfIdentity(checkNotNull(identity)))
    }

    private fun rowsOf(vararg entries: ArchiveEntry) = ArchiveEntryRow.fromList(entries.toList())

    private fun file(name: String, index: Int) =
        ArchiveEntry.File(name, sizeBytes = null, lastModifiedMillis = null, isEncrypted = false, key = ArchiveEntryKey.Item(index))

    private fun folder(name: String) =
        ArchiveEntry.Folder(name, lastModifiedMillis = null, contents = ArchiveFolder(emptyList()), key = ArchiveEntryKey.Folder(name))
}
