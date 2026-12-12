package com.todokanai.composepracticenew.data.progress

class ProgressThrottle(
    private val intervalNanos: Long = DEFAULT_INTERVAL_NANOS,
    private val now: () -> Long = System::nanoTime
) {
    private var prevProgress: Int? = null
    private var lastReportAt: Long? = null

    fun markReportIfDue(progress: Int?): Boolean {
        val time = now()
        val last = lastReportAt
        val percentChanged = progress != null && progress != prevProgress
        val intervalElapsed = last == null || time - last >= intervalNanos
        if (!percentChanged && !intervalElapsed) return false
        if (progress != null) prevProgress = progress
        lastReportAt = time
        return true
    }

    companion object {
        const val DEFAULT_INTERVAL_NANOS = 200_000_000L
    }
}
