package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.ArchiveEntryKey
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import com.todokanai.composepracticenew.ui.model.ArchiveSelectMode
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.clickActionOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveRowClickActionTest {

    @Test
    fun `다중 선택 중에는 모든 종류의 행을 토글한다`() {
        ArchiveEntryRowKind.values().forEach { kind ->
            assertEquals("$kind", ItemClickAction.TOGGLE, ArchiveSelectMode.MULTI_SELECT.clickActionOf(row(kind)))
        }
    }

    @Test
    fun `기본 모드와 이동 모드에서는 폴더만 열고 나머지는 무시한다`() {
        listOf(ArchiveSelectMode.NONE, ArchiveSelectMode.MOVING).forEach { mode ->
            ArchiveEntryRowKind.values().forEach { kind ->
                val expected = if (kind == ArchiveEntryRowKind.FOLDER) ItemClickAction.OPEN else ItemClickAction.IGNORE
                assertEquals("$mode $kind", expected, mode.clickActionOf(row(kind)))
            }
        }
    }

    private fun row(kind: ArchiveEntryRowKind) =
        ArchiveEntryRow(name = "a", kind = kind, size = null, lastModified = null, key = ArchiveEntryKey.Folder("a"))
}
