package com.todokanai.inputpolicy.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** [SettledInput]이 입력을 받기 시작하기 전의 입력을 버리고, 그 뒤의 입력은 매번 처리하는지 검증하는 단위 테스트. */
class SettledInputTest {

    @Test
    fun `받기 시작하기 전의 입력은 버린다`() {
        val input = SettledInput()
        var runs = 0

        input.run { runs++ }

        assertEquals(0, runs)
        assertFalse(input.isSettled)
    }

    @Test
    fun `받기 시작한 뒤에는 입력마다 처리한다`() {
        val input = SettledInput()
        var runs = 0

        input.settle()
        repeat(2) { input.run { runs++ } }

        assertEquals(2, runs)
    }
}
