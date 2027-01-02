package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.ArchiveEntryKey
import org.junit.Assert.assertEquals
import org.junit.Test
import com.todokanai.composepracticenew.model.ArchiveEntryKey as DomainArchiveEntryKey

class ArchiveEntryKeyTest {

    private val pairs = listOf(
        DomainArchiveEntryKey.Item(1) to ArchiveEntryKey.Item(1),
        DomainArchiveEntryKey.Folder("dir") to ArchiveEntryKey.Folder("dir"),
        DomainArchiveEntryKey.UnsafePath(1) to ArchiveEntryKey.UnsafePath(1),
    )

    @Test
    fun `domain 키를 종류와 값이 같은 화면 키로 바꾼다`() {
        assertEquals(pairs.map { it.second }, pairs.map { ArchiveEntryKey.from(it.first) })
    }

    @Test
    fun `화면 키를 종류와 값이 같은 domain 키로 되돌린다`() {
        assertEquals(pairs.map { it.first }, pairs.map { it.second.toDomain() })
    }
}
