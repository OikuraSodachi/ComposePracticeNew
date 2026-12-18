package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.ProgressPhase
import org.junit.Assert.assertEquals
import org.junit.Test

class PreparationProgressReporterTest {

    private var now = 0L
    private val reported = mutableListOf<ProgressPhase>()
    private val reporter = PreparationProgressReporter(IndeterminateProgressReporter({ reported += it }, ProgressThrottle(intervalNanos = 100, now = { now })))

    @Test
    fun `보고 간격 안에 찾은 항목은 보고하지 않고 세기만 해 다음 보고에 담는다`() {
        reporter.onEntryFound("a")
        now = 50
        reporter.onEntryFound("b")
        now = 100
        reporter.onEntryFound("c")

        assertEquals(listOf(IndeterminatePhase.Preparing(1, "a"), IndeterminatePhase.Preparing(3, "c")), reported)
    }
}
