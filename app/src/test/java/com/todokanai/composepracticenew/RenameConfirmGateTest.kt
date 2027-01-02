package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.RenameConflict
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.viewmodel.RenameConfirmGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RenameConfirmGateTest {

    private val gate = RenameConfirmGate(CoroutineScope(Dispatchers.Unconfined))
    private val calls = mutableListOf<OnNameTaken>()

    @Test
    fun `겹침이 없거나 종류가 다르면 덮어쓰지 않는 실행을 즉시 한다`() {
        gate.request("c.txt", RenameConflict.NONE, RenameOverwrite.REPLACE_FILE) { calls += it }
        gate.request("x", RenameConflict.TYPE_MISMATCH, RenameOverwrite.REPLACE_FILE) { calls += it }

        assertEquals(listOf(OnNameTaken.FAIL, OnNameTaken.FAIL), calls)
        assertNull(gate.pending.value)
    }

    @Test
    fun `파일·폴더 겹침은 덮어쓰기 결과를 담아 확인을 기다렸다가 확인하면 덮어쓰기로 실행한다`() {
        gate.request("b.txt", RenameConflict.FILE, RenameOverwrite.REPLACE_FILE) { calls += it }
        assertEquals(emptyList<OnNameTaken>(), calls)
        assertEquals("b.txt", gate.pending.value?.newName)
        assertEquals(RenameOverwrite.REPLACE_FILE, gate.pending.value?.overwrite)

        gate.confirm()

        assertEquals(listOf(OnNameTaken.OVERWRITE), calls)
        assertNull(gate.pending.value)
    }

    @Test
    fun `취소하면 실행하지 않고, 대기 중에 들어온 새 요청은 무시한다`() {
        gate.request("b.txt", RenameConflict.FOLDER, RenameOverwrite.MERGE_FOLDER) { calls += it }
        gate.request("c.txt", RenameConflict.NONE, RenameOverwrite.REPLACE_FILE) { calls += it }
        assertEquals("b.txt", gate.pending.value?.newName)

        gate.cancel()
        gate.confirm()

        assertEquals(emptyList<OnNameTaken>(), calls)
        assertNull(gate.pending.value)
    }

    @Test
    fun `화면에 보이는 확인 대기가 바뀌기 전에 다시 확인해도 한 번만 실행하고, 그때 온 새 요청은 받는다`() = runTest {
        val gate = RenameConfirmGate(backgroundScope)
        gate.request("b.txt", RenameConflict.FILE, RenameOverwrite.REPLACE_FILE) { calls += it }
        runCurrent()

        gate.confirm()
        assertEquals("b.txt", gate.pending.value?.newName)
        gate.confirm()
        gate.request("c.txt", RenameConflict.FILE, RenameOverwrite.REPLACE_FILE) { calls += it }
        runCurrent()

        assertEquals(listOf(OnNameTaken.OVERWRITE), calls)
        assertEquals("c.txt", gate.pending.value?.newName)
    }
}
