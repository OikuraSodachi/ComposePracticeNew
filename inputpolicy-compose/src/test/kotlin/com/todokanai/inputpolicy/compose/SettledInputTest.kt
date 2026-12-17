package com.todokanai.inputpolicy.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class SettledInputTest {

    @Test
    fun `받기 시작하기 전의 입력은 버린다`() {
        val input = SettledInput()
        var runs = 0

        input.run { runs++ }

        assertEquals(0, runs)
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
