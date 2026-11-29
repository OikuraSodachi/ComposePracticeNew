package com.todokanai.inputpolicy.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [OnceInput]이 처음 입력만 처리하고 그 뒤의 입력을 버리는지 검증하는 단위 테스트. */
class OnceInputTest {

    @Test
    fun `처음 입력만 처리한다`() {
        val once = OnceInput()
        var runs = 0

        repeat(2) { once.run { runs++ } }

        assertEquals(1, runs)
        assertTrue(once.isConsumed)
    }

    @Test
    fun `처리 중에 다시 들어온 입력도 버린다`() {
        val once = OnceInput()
        var runs = 0

        once.run {
            runs++
            once.run { runs++ }
        }

        assertEquals(1, runs)
    }

    @Test
    fun `입력 전에는 처리하지 않은 상태다`() {
        assertFalse(OnceInput().isConsumed)
    }
}
