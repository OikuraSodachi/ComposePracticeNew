package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.ConflictResolution
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.NameCollisionGroup
import com.todokanai.composepracticenew.ui.model.PendingConflict
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.viewmodel.ConflictGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConflictGateTest {

    private val gate = ConflictGate(CoroutineScope(Dispatchers.Unconfined))
    private val executions = mutableListOf<List<FileHolderItem>>()
    private var cancels = 0
    private val targets = listOf(item("a.txt"), item("b.txt"))

    @Test
    fun `충돌이 없으면 바로 실행한다`() {
        val executed = request(targets, emptyList())

        assertTrue(executed)
        assertEquals(listOf(emptyList<FileHolderItem>()), executions)
        assertNull(gate.pending.value)
    }

    @Test
    fun `충돌이 있으면 충돌 항목과 함께 확인을 기다린다`() {
        val executed = request(targets, listOf(targets[0]))

        assertFalse(executed)
        assertEquals(PendingConflict(0, targets, listOf(targets[0]), emptyList()), pendingIgnoringId())
        assertTrue(executions.isEmpty())
    }

    @Test
    fun `충돌이 없어도 함께 보내는 항목끼리 겹칠 수 있으면 확인을 기다린다`() {
        val collisions = listOf(NameCollisionGroup(null, listOf("a.txt", "A.txt")))

        val executed = request(targets, emptyList(), collisions)

        assertFalse(executed)
        assertEquals(PendingConflict(0, targets, emptyList(), collisions), pendingIgnoringId())
        assertTrue(executions.isEmpty())
    }

    @Test
    fun `덮어쓰기를 고르면 건너뛸 항목 없이 실행한다`() {
        request(targets, listOf(targets[0]))

        assertTrue(gate.resolve(pendingId(), ConflictResolution.OVERWRITE))
        assertEquals(listOf(emptyList<FileHolderItem>()), executions)
        assertNull(gate.pending.value)
    }

    @Test
    fun `건너뛰기를 고르면 충돌 항목을 건너뛰고 실행한다`() {
        request(targets, listOf(targets[0]))

        assertTrue(gate.resolve(pendingId(), ConflictResolution.SKIP))
        assertEquals(listOf(listOf(targets[0])), executions)
        assertNull(gate.pending.value)
    }

    @Test
    fun `취소하면 실행하지 않고 취소 함수를 부른 뒤 확인 대기를 끝낸다`() {
        request(targets, listOf(targets[0]))

        assertFalse(gate.resolve(pendingId(), ConflictResolution.CANCEL))
        assertTrue(executions.isEmpty())
        assertEquals(1, cancels)
        assertNull(gate.pending.value)
    }

    @Test
    fun `확인을 기다리는 동안 들어온 요청은 버리지 않고 앞의 확인이 끝나면 묻는다`() {
        val later = listOf(item("c.txt"))
        request(targets, listOf(targets[0]))

        assertFalse(request(later, later))
        assertEquals(PendingConflict(0, targets, listOf(targets[0]), emptyList()), pendingIgnoringId())

        gate.resolve(pendingId(), ConflictResolution.OVERWRITE)
        assertEquals(PendingConflict(0, later, later, emptyList()), pendingIgnoringId())

        gate.resolve(pendingId(), ConflictResolution.SKIP)
        assertEquals(listOf(emptyList(), later), executions)
        assertNull(gate.pending.value)
    }

    @Test
    fun `모두 버리면 실행하지도 취소 함수를 부르지도 않는다`() {
        request(targets, listOf(targets[0]))
        request(listOf(item("c.txt")), listOf(item("c.txt")))

        gate.discardAll()

        assertNull(gate.pending.value)
        assertTrue(executions.isEmpty())
        assertEquals(0, cancels)
    }

    @Test
    fun `이미 처리한 충돌에 대한 선택은 줄의 다음 충돌에 적용하지 않는다`() {
        val later = listOf(item("c.txt"))
        request(targets, listOf(targets[0]))
        request(later, later)
        val first = pendingId()

        assertTrue(gate.resolve(first, ConflictResolution.OVERWRITE))
        assertFalse(gate.resolve(first, ConflictResolution.OVERWRITE))

        assertEquals(listOf(emptyList<FileHolderItem>()), executions)
        assertEquals(PendingConflict(0, later, later, emptyList()), pendingIgnoringId())
    }

    @Test
    fun `내용이 같은 충돌도 따로 구분한다`() {
        request(targets, listOf(targets[0]))
        request(targets, listOf(targets[0]))
        val first = pendingId()

        gate.resolve(first, ConflictResolution.CANCEL)

        assertFalse(gate.resolve(first, ConflictResolution.CANCEL))
        assertEquals(1, cancels)
        assertNotEquals(first, pendingId())
    }

    @Test
    fun `화면에 보이는 충돌이 바뀌기 전에 같은 선택이 다시 와도 줄의 다음 충돌에 적용하지 않는다`() = runTest {
        val gate = ConflictGate(backgroundScope)
        val later = listOf(item("c.txt"))
        gate.request(targets, listOf(targets[0]), emptyList(), onCancel = { cancels++ }) { executions += it }
        gate.request(later, later, emptyList(), onCancel = { cancels++ }) { executions += it }
        runCurrent()
        val shown = gate.pending.value!!.id

        assertTrue(gate.resolve(shown, ConflictResolution.OVERWRITE))
        assertEquals(shown, gate.pending.value?.id)
        assertFalse(gate.resolve(shown, ConflictResolution.OVERWRITE))

        assertEquals(listOf(emptyList<FileHolderItem>()), executions)
    }

    private fun pendingId(): Long = gate.pending.value!!.id

    private fun pendingIgnoringId(): PendingConflict? = gate.pending.value?.copy(id = 0)

    private fun request(targets: List<FileHolderItem>, conflicts: List<FileHolderItem>, collisions: List<NameCollisionGroup> = emptyList()) =
        gate.request(targets, conflicts, collisions, onCancel = { cancels++ }) { executions += it }

    private fun item(name: String) = FileHolderItem(path = "/src/$name", isDirectory = false, name = name, size = null, lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = StorageKind.LOCAL)
}
