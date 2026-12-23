package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.TEST_LISTING
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.toNonEmptySetOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArchiveSelectionStateHolderTest {

    private val first = ArchiveEntryKey.Item(0)
    private val second = ArchiveEntryKey.Item(1)
    private val moved = ArchiveEntrySelection<ArchiveEntryKey.Placed>("/s/a.zip", TEST_LISTING, emptyList(), setOf(first).toNonEmptySetOrNull()!!)

    private val holder = ArchiveSelectionStateHolder()

    @Test
    fun `다중 선택 중에 다시 시작해도 고른 항목을 바꾸지 않는다`() {
        holder.startMultiSelect(first)
        holder.startMultiSelect(second)

        assertEquals(ArchiveSelection.MultiSelect(setOf(first)), holder.state.value)
    }

    @Test
    fun `토글은 없는 키를 더하고 있는 키를 빼며 모두 빠져도 다중 선택을 유지한다`() {
        holder.startMultiSelect(first)

        holder.toggle(second)
        assertEquals(ArchiveSelection.MultiSelect(setOf(first, second)), holder.state.value)
        holder.toggle(first)
        holder.toggle(second)
        assertEquals(ArchiveSelection.MultiSelect(emptySet()), holder.state.value)
    }

    @Test
    fun `다중 선택이 아니면 토글·교체·이동 시작을 무시한다`() {
        holder.toggle(first)
        holder.replaceSelection(setOf(first))
        holder.startMoving(moved)

        assertEquals(ArchiveSelection.None, holder.state.value)
    }

    @Test
    fun `이동 중에는 선택을 시작하거나 바꾸거나 끝내지 않는다`() {
        startMoving()

        holder.startMultiSelect(second)
        holder.toggle(second)
        holder.replaceSelection(setOf(second))
        holder.endMultiSelect()

        assertEquals(ArchiveSelection.Moving(moved), holder.state.value)
    }

    @Test
    fun `옮길 항목은 한 번만 꺼내며 꺼내면 기본 모드로 돌아간다`() {
        startMoving()

        assertEquals(moved, holder.takeMoving())
        assertEquals(ArchiveSelection.None, holder.state.value)
        assertNull(holder.takeMoving())
    }

    @Test
    fun `다중 선택 중에는 이동을 꺼내거나 취소해도 선택이 그대로다`() {
        holder.startMultiSelect(first)

        assertNull(holder.takeMoving())
        holder.cancelMoving()

        assertEquals(ArchiveSelection.MultiSelect(setOf(first)), holder.state.value)
    }

    @Test
    fun `이동을 취소하면 기본 모드로 돌아가고 옮길 항목이 남지 않는다`() {
        startMoving()

        holder.cancelMoving()

        assertEquals(ArchiveSelection.None, holder.state.value)
        assertNull(holder.takeMoving())
    }

    @Test
    fun `초기화하면 다중 선택도 이동도 끝낸다`() {
        holder.startMultiSelect(first)
        holder.reset()
        assertEquals(ArchiveSelection.None, holder.state.value)

        startMoving()
        holder.reset()
        assertEquals(ArchiveSelection.None, holder.state.value)
    }

    private fun startMoving() {
        holder.startMultiSelect(first)
        holder.startMoving(moved)
    }
}
