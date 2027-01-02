package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.StorageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem

class UnknownSizeAndTimeTest {

    @Test
    fun `크기를 모르는 파일은 크기 문구가 없고, 0바이트 파일은 있다`() {
        assertNull(fileOf(sizeBytes = null).size)
        assertEquals("0", fileOf(sizeBytes = 0).size?.take(1))
    }

    @Test
    fun `압축 항목은 모르는 크기와 수정 시각의 문구가 없다`() {
        val row = ArchiveEntryRow.fromList(
            listOf(ArchiveEntry.File("a.txt", sizeBytes = null, lastModifiedMillis = null, isEncrypted = false, key = ArchiveEntryKey.Item(0)))
        ).single()

        assertNull(row.size)
        assertNull(row.lastModified)
    }

    private fun fileOf(sizeBytes: Long?) = FileHolderItem.fromList(
        listOf(DomainFileHolderItem(path = "/d/a.txt", isDirectory = false, name = "a.txt", sizeBytes = sizeBytes, lastModifiedMillis = 0L)),
        StorageKind.LOCAL
    ).single()
}
