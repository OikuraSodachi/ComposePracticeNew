package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.compose.dialog.settleKeyOf
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UploadCheckingSettleKeyTest {

    @Test
    fun `숨어 있으면 확인이 진행 중이어도 키가 없다`() {
        assertNull(settleKeyOf(checkId = 0L, visible = false))
    }

    @Test
    fun `창이 처음 보이면 키가 바뀐다`() {
        assertNotEquals(settleKeyOf(checkId = 0L, visible = false), settleKeyOf(checkId = 0L, visible = true))
    }

    @Test
    fun `보이는 동안 멈출 확인이 바뀌면 키가 바뀐다`() {
        assertNotEquals(settleKeyOf(checkId = 0L, visible = true), settleKeyOf(checkId = 1L, visible = true))
    }
}
