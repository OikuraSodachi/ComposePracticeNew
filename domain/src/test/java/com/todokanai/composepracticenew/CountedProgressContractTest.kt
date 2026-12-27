package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ProgressPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CountedProgressContractTest {

    @Test
    fun `전체 수가 0이면 만들 때 실패한다`() {
        assertThrows(IllegalArgumentException::class.java) { ProgressPhase.Counted(0, passedOver = 0, 0, "a") }
    }

    @Test
    fun `처리 수가 전체 수를 넘으면 만들 때 실패한다`() {
        assertThrows(IllegalArgumentException::class.java) { ProgressPhase.Counted(3, passedOver = 0, 2, "a") }
    }

    @Test
    fun `처리 수가 음수면 만들 때 실패한다`() {
        assertThrows(IllegalArgumentException::class.java) { ProgressPhase.Counted(-1, passedOver = 0, 2, "a") }
    }

    @Test
    fun `넘어간 항목 수가 음수이거나 처리한 항목 수보다 크면 만들 수 없다`() {
        assertThrows(IllegalArgumentException::class.java) { ProgressPhase.Counted(1, passedOver = -1, 2, "a") }
        assertThrows(IllegalArgumentException::class.java) { ProgressPhase.Counted(1, passedOver = 2, 2, "a") }
    }

    @Test
    fun `계약 안의 값은 퍼센트를 낸다`() {
        assertEquals(100, ProgressPhase.Counted(2, passedOver = 0, 2, "a").percent)
    }
}
