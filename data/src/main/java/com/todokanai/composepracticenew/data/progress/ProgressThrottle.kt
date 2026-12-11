package com.todokanai.composepracticenew.data.progress

class ProgressThrottle(
    private val intervalNanos: Long = DEFAULT_INTERVAL_NANOS,
    private val now: () -> Long = System::nanoTime
) {
    /** 마지막으로 보고한 퍼센트. 초기값 -1은 "아직 보고 없음". */
    private var prevProgress = -1
    /** 마지막 보고 시각. null이면 아직 보고 없음. */
    private var lastReportAt: Long? = null

    /**
     * 이번 진행 상태를 보고해야 하면 true를 반환하고 보고 기록을 갱신한다.
     * @param progress 현재 퍼센트. null이면 시간 기준만 적용한다
     * @return 보고해야 하면 true
     */
    fun shouldReport(progress: Int?): Boolean {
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
