package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.archiveSelection
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalTransferMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 화면 하나의 선택 상태가 허용된 전환으로만 바뀌고, 기본·전송 목적지 상태에 선택이 남지 않는지 검증하는 단위 테스트. */
class SelectionStateHolderTest {

    private val holder = SelectionStateHolder<SelectMode.LocalOperation, LocalTransferMode>()
    private val a = item("/a")
    private val b = item("/b")

    @Test
    fun `다중 선택을 시작하면 첫 항목만 선택된다`() {
        holder.startMultiSelect(a)

        assertEquals(SelectionState.MultiSelect(listOf(a)), holder.state.value)
    }

    @Test
    fun `작업 확인 단계로 가면 선택을 유지한다`() {
        holder.startMultiSelect(a)
        holder.add(b)

        holder.enterOperation(SelectMode.LocalOperation.Copy)

        assertEquals(SelectionState.Operation(SelectMode.LocalOperation.Copy, listOf(a, b)), holder.state.value)
    }

    @Test
    fun `작업 확인 단계에서 취소하면 선택 없이 기본 모드가 된다`() {
        holder.startMultiSelect(a)
        holder.enterOperation(SelectMode.LocalOperation.Move)

        holder.reset()

        assertEquals(SelectionState.Default, holder.state.value)
        assertEquals(emptyList<FileHolderItem>(), holder.state.value.selected)
    }

    @Test
    fun `전송을 받으면 이 화면의 선택을 버리고 대기 목록만 가진다`() {
        holder.startMultiSelect(a)

        holder.receive(SelectMode.Download(listOf(b)))

        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(b))), holder.state.value)
        assertEquals(emptyList<FileHolderItem>(), holder.state.value.selected)
    }

    @Test
    fun `전송 목적지 확인에서 취소하면 대기 목록도 사라진다`() {
        holder.receive(SelectMode.Download(listOf(b)))

        holder.reset()

        assertEquals(SelectionState.Default, holder.state.value)
    }

    @Test
    fun `다중 선택이 아니면 선택 편집과 작업 진입은 상태를 바꾸지 않는다`() {
        holder.add(a)
        holder.replaceSelection(listOf(a, b))
        holder.enterOperation(SelectMode.LocalOperation.Copy)
        assertEquals(SelectionState.Default, holder.state.value)

        holder.receive(SelectMode.Download(listOf(b)))
        holder.add(a)
        holder.enterOperation(SelectMode.LocalOperation.Copy)
        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(b))), holder.state.value)
    }

    @Test
    fun `다중 선택 중 항목을 빼고 범위로 바꿀 수 있다`() {
        holder.startMultiSelect(a)
        holder.add(b)
        holder.remove(a)
        assertEquals(SelectionState.MultiSelect(listOf(b)), holder.state.value)

        holder.replaceSelection(listOf(a, b))
        assertEquals(SelectionState.MultiSelect(listOf(a, b)), holder.state.value)
    }

    @Test
    fun `같은 경로의 항목은 다시 더하거나 범위에 겹쳐도 하나만 남는다`() {
        // 목록을 다시 조회하면 같은 경로라도 수정 시각이 다른 새 항목이 된다
        val refreshedA = a.copy(lastModifiedMillis = 1L)
        holder.startMultiSelect(a)

        holder.add(refreshedA)
        assertEquals(SelectionState.MultiSelect(listOf(a)), holder.state.value)

        holder.replaceSelection(listOf(a, b, refreshedA))
        assertEquals(SelectionState.MultiSelect(listOf(a, b)), holder.state.value)

        holder.remove(refreshedA)
        assertEquals(SelectionState.MultiSelect(listOf(b)), holder.state.value)
    }

    @Test
    fun `전송 대기를 버리면 기본 모드가 된다`() {
        holder.receive(SelectMode.Download(listOf(b)))

        holder.discardReceiving { true }

        assertEquals(SelectionState.Default, holder.state.value)
    }

    @Test
    fun `버릴 전송이 아닌 대기는 남는다`() {
        val copy = SelectMode.ArchiveCopy(archiveSelection)
        holder.receive(copy)

        holder.discardReceiving { it is SelectMode.Download }

        assertEquals(SelectionState.Receiving(copy), holder.state.value)
    }

    @Test
    fun `전송 대기를 버려도 이 화면의 선택과 작업 상태는 남는다`() {
        holder.startMultiSelect(a)
        holder.discardReceiving { true }
        assertEquals(SelectionState.MultiSelect(listOf(a)), holder.state.value)

        holder.enterOperation(SelectMode.LocalOperation.Move)
        holder.discardReceiving { true }
        assertEquals(SelectionState.Operation(SelectMode.LocalOperation.Move, listOf(a)), holder.state.value)
    }

    @Test
    fun `다중 선택을 꺼내면 그 선택을 돌려주고 기본 모드가 된다`() {
        holder.startMultiSelect(a)
        holder.add(b)

        val submitted = holder.submit()

        assertEquals(listOf(a, b), submitted?.items)
        assertEquals(SelectionState.Default, holder.state.value)
    }

    @Test
    fun `작업 확인 단계의 선택을 꺼내면 그 선택을 돌려주고 기본 모드가 된다`() {
        holder.startMultiSelect(a)
        holder.enterOperation(SelectMode.LocalOperation.Copy)

        val submitted = holder.submit()

        assertEquals(listOf(a), submitted?.items)
        assertEquals(SelectionState.Default, holder.state.value)
    }

    @Test
    fun `한 항목만 고른 선택은 그 항목으로 꺼내고 둘 이상이면 꺼내지 않고 선택을 그대로 둔다`() {
        holder.startMultiSelect(a)
        holder.add(b)

        assertNull(holder.submitSingle())
        assertEquals(SelectionState.MultiSelect(listOf(a, b)), holder.state.value)

        holder.remove(b)
        assertEquals(a, holder.submitSingle()?.item)
        assertEquals(SelectionState.Default, holder.state.value)
    }

    @Test
    fun `한 번 꺼낸 선택은 다시 꺼낼 수 없다`() {
        holder.startMultiSelect(a)
        holder.submit()

        assertNull(holder.submit())
    }

    @Test
    fun `다중 선택에서 항목을 모두 해제했으면 꺼내지 않고 다중 선택을 그대로 둔다`() {
        holder.startMultiSelect(a)
        holder.remove(a)

        assertNull(holder.submit())
        assertEquals(SelectionState.MultiSelect(emptyList<FileHolderItem>()), holder.state.value)
    }

    @Test
    fun `전송 목적지 확인 중에는 꺼내지 않고 대기 목록을 그대로 둔다`() {
        holder.receive(SelectMode.Download(listOf(a)))

        assertNull(holder.submit())
        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(a))), holder.state.value)
    }

    @Test
    fun `새 목록에 맞추면 목록에 없는 항목을 빼고 남은 항목을 목록의 항목으로 바꾼다`() {
        holder.startMultiSelect(a)
        holder.add(b)
        val newerB = item("/b", sizeBytes = 10L)

        holder.retainListed(listOf(item("/c"), newerB))

        assertEquals(SelectionState.MultiSelect(listOf(newerB)), holder.state.value)
    }

    @Test
    fun `새 목록에 선택한 항목이 하나도 없으면 빈 선택으로 다중 선택을 유지한다`() {
        holder.startMultiSelect(a)

        holder.retainListed(emptyList())

        assertEquals(SelectionState.MultiSelect(emptyList()), holder.state.value)
    }

    @Test
    fun `작업 목적지 확인 중에는 새 목록에 맞추지 않는다`() {
        holder.startMultiSelect(a)
        holder.enterOperation(SelectMode.LocalOperation.Copy)

        holder.retainListed(emptyList())

        assertEquals(SelectionState.Operation(SelectMode.LocalOperation.Copy, listOf(a)), holder.state.value)
    }

    @Test
    fun `다중 선택을 끝내면 기본 모드가 된다`() {
        holder.startMultiSelect(a)

        holder.endMultiSelect()

        assertEquals(SelectionState.Default, holder.state.value)
    }

    @Test
    fun `작업 목적지 확인과 전송 대기는 다중 선택 끝내기로 바뀌지 않는다`() {
        holder.startMultiSelect(a)
        holder.enterOperation(SelectMode.LocalOperation.Move)
        holder.endMultiSelect()
        assertEquals(SelectionState.Operation(SelectMode.LocalOperation.Move, listOf(a)), holder.state.value)

        holder.receive(SelectMode.Download(listOf(b)))
        holder.endMultiSelect()
        assertEquals(SelectionState.Receiving(SelectMode.Download(listOf(b))), holder.state.value)
    }

    private fun item(path: String, sizeBytes: Long? = null) =
        FileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = sizeBytes, lastModifiedMillis = 0L)
}
