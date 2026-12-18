package com.todokanai.composepracticenew.data.ftp

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class WriteDeadlineTest {

    private val scheduler = ManualScheduler()
    private var expiredCount = 0

    @After
    fun tearDown() {
        scheduler.shutdownNow()
    }

    @Test
    fun `쓰기가 끝나기 전에 제한 시간이 지나면 한 번 닫고 뒤에 끝난 쓰기도 제때 끝나지 않은 것으로 본다`() {
        val deadline = WriteDeadline(scheduler, TIMEOUT_MILLIS) { expiredCount++ }

        scheduler.runScheduled()
        deadline.finish()

        assertEquals(1, expiredCount)
        assertTrue(deadline.expired)
    }

    @Test
    fun `쓰기가 먼저 끝나면 그 뒤에 감시 동작이 실행돼도 닫지 않는다`() {
        val deadline = WriteDeadline(scheduler, TIMEOUT_MILLIS) { expiredCount++ }

        deadline.finish()
        scheduler.runScheduled()

        assertEquals(0, expiredCount)
        assertFalse(deadline.expired)
    }

    @Test
    fun `finish를 여러 번 불러도 먼저 정한 결과가 바뀌지 않는다`() {
        val finishedFirst = WriteDeadline(scheduler, TIMEOUT_MILLIS) { expiredCount++ }
        finishedFirst.finish()
        finishedFirst.finish()
        scheduler.runScheduled()

        assertEquals(0, expiredCount)
        assertFalse(finishedFirst.expired)

        val expiredFirst = WriteDeadline(scheduler, TIMEOUT_MILLIS) { expiredCount++ }
        scheduler.runScheduled()
        expiredFirst.finish()
        expiredFirst.finish()

        assertEquals(1, expiredCount)
        assertTrue(expiredFirst.expired)
    }

    private class ManualScheduler : ScheduledThreadPoolExecutor(1) {

        private var scheduled: Runnable? = null

        override fun schedule(command: Runnable, delay: Long, unit: TimeUnit): ScheduledFuture<*> {
            scheduled = command
            return super.schedule(Runnable {}, delay, unit)
        }

        fun runScheduled() {
            checkNotNull(scheduled).run()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 60_000L
    }
}
