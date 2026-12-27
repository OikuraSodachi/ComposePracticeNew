package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.operation.RemainingTimeEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class RemainingTimeEstimatorTest {

    private val time = TestTimeSource()
    private val estimator = RemainingTimeEstimator(time)

    @Test
    fun `일정한 속도면 남은 바이트를 그 속도로 나눈 시간이다`() {
        assertEquals(6.seconds, runAt(bytesPerSecond = 100, from = 0, seconds = 4))
    }

    @Test
    fun `표본이 3초 모이기 전에는 추정하지 않는다`() {
        assertNull(runAt(bytesPerSecond = 100, from = 0, seconds = 2))
    }

    @Test
    fun `속도가 바뀌면 최근 10초의 속도만 따른다`() {
        runAt(bytesPerSecond = 1_000, from = 0, seconds = 20, total = 100_000)

        assertEquals(790.seconds, runAt(bytesPerSecond = 100, from = 20_000, seconds = 10, total = 100_000))
    }

    @Test
    fun `넘어간 바이트는 남은 양에서만 빠지고 속도에 들지 않는다`() {
        estimator.estimateAfter(bytes(0))
        time += 4.seconds

        assertEquals(4.seconds, estimator.estimateAfter(bytes(written = 600, passedOver = 200, total = 1_000)))
    }

    @Test
    fun `넘어가기만 했으면 속도를 몰라 추정하지 않는다`() {
        estimator.estimateAfter(bytes(0))
        time += 4.seconds

        assertNull(estimator.estimateAfter(bytes(written = 600, passedOver = 600)))
    }

    @Test
    fun `개수로 세는 단계는 남은 항목 수로 추정한다`() {
        estimator.estimateAfter(ProgressPhase.Counted(0, passedOver = 0, 10, "a"))
        time += 4.seconds

        assertEquals(6.seconds, estimator.estimateAfter(ProgressPhase.Counted(4, passedOver = 0, 10, "b")))
    }

    @Test
    fun `넘어간 항목은 남은 개수에서만 빠지고 속도에 들지 않는다`() {
        estimator.estimateAfter(ProgressPhase.Counted(0, passedOver = 0, 1_000, "a"))
        estimator.estimateAfter(ProgressPhase.Counted(500, passedOver = 500, 1_000, "b"))
        time += 4.seconds

        assertEquals(46.seconds, estimator.estimateAfter(ProgressPhase.Counted(540, passedOver = 500, 1_000, "c")))
    }

    @Test
    fun `크기를 모르는 파일이 섞이거나 셀 수 없는 단계면 추정하지 않는다`() {
        val partlyUnknown = ByteAmount.PartlyUnknown(KnownSizeProgress(100, 50, 0, 1, 0))
        listOf(
            ProgressPhase.Bytes(partlyUnknown, 50, 0, 1, 2, null),
            IndeterminatePhase.Preparing(3, "a"),
            ProgressPhase.Starting
        ).forEach { phase ->
            runAt(bytesPerSecond = 100, from = 0, seconds = 4)
            assertNull(estimator.estimateAfter(phase))
        }
    }

    @Test
    fun `남은 양이 없으면 추정하지 않는다`() {
        assertNull(runAt(bytesPerSecond = 250, from = 0, seconds = 4))
    }

    @Test
    fun `5초 동안 나아가지 않으면 보고가 이어져도 멈춘 것이고 다시 나아가면 멈춘 시간을 빼고 추정한다`() {
        runAt(bytesPerSecond = 100, from = 0, seconds = 4)
        time += 4.seconds
        estimator.estimateAfter(bytes(400))
        assertFalse(estimator.isStalled())
        time += 1.seconds
        assertTrue(estimator.isStalled())

        time += 60.seconds
        assertEquals(2.seconds, runAt(bytesPerSecond = 100, from = 400, seconds = 4))
    }

    private fun runAt(bytesPerSecond: Long, from: Long, seconds: Int, total: Long = 1_000): Duration? {
        var last = estimator.estimateAfter(bytes(from, total = total))
        repeat(seconds) { second ->
            time += 1.seconds
            last = estimator.estimateAfter(bytes(from + bytesPerSecond * (second + 1), total = total))
        }
        return last
    }

    private fun bytes(written: Long, passedOver: Long = 0, total: Long = 1_000) =
        ProgressPhase.Bytes(ByteAmount.Known((written * 100 / total).toInt(), total), written, passedOver, 1, 1, null)
}
