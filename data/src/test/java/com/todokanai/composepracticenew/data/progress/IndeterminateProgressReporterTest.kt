package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase
import org.junit.Assert.assertEquals
import org.junit.Test

/** [IndeterminateProgressReporter]가 보고할 때만 단계를 만드는지 검증하는 단위 테스트. */
class IndeterminateProgressReporterTest {

    /** 테스트가 정하는 현재 시각(나노초). */
    private var now = 0L
    private val reported = mutableListOf<ProgressPhase>()
    private val reporter = IndeterminateProgressReporter({ reported += it }, ProgressThrottle(intervalNanos = 100, now = { now }))

    @Test
    fun `보고 간격 안에서는 단계를 만드는 함수를 부르지 않는다`() {
        var built = 0

        listOf(0L, 50L, 100L).forEach { time ->
            now = time
            reporter.report { built++; IndeterminatePhase.Preparing(built, "x") }
        }

        assertEquals(2, built)
        assertEquals(listOf(IndeterminatePhase.Preparing(1, "x"), IndeterminatePhase.Preparing(2, "x")), reported)
    }
}
