package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.usecase.ConnectionLossNoticeUseCase
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionLossNoticesTest {

    private val notices = ConnectionLossNotices()

    @Test
    fun `보여 주는 도중 새 연결을 시작하면 끊김 표시를 거둔다`() = runTest {
        var withdrawn = false
        notices.connectedSessionLost()
        backgroundScope.launch {
            ConnectionLossNoticeUseCase(notices).deliver {
                try {
                    awaitCancellation()
                } finally {
                    withdrawn = true
                }
            }
        }
        runCurrent()

        notices.connectionStarted()
        runCurrent()

        assertTrue(withdrawn)
        assertEquals(0, notices.pending.value.size)
    }

    @Test
    fun `표시를 거둔 뒤 새로 끊기면 그 끊김은 알린다`() = runTest {
        val shown = mutableListOf<Int>()
        var showing = 0
        notices.connectedSessionLost()
        backgroundScope.launch {
            ConnectionLossNoticeUseCase(notices).deliver {
                val n = ++showing
                if (n == 1) awaitCancellation()
                shown += n
            }
        }
        runCurrent()

        notices.connectionStarted()
        notices.connectedSessionLost()
        runCurrent()

        assertEquals(listOf(2), shown)
    }
}
