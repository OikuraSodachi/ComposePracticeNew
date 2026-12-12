package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount

/** 같은 퍼센트가 오래 이어져도 누적 바이트 표시가 멈춘 것처럼 보이지 않도록 시간 간격으로도 보고한다. 100%는 끝났다는 뜻이므로 진행 중에는 [MAX_PERCENT_BEFORE_COMPLETION]까지만 낸다. 전체 크기가 0이면 나눌 기준이 없어 진행 중에는 퍼센트를 내지 않는다. */
internal class PercentCounting(
    total: TransferTotal.Known,
    private val throttle: ProgressThrottle
) : ProgressCounting {

    private val totalBytes = total.bytes

    override fun startReading(): ByteAmount = ByteAmount.Known(0, totalBytes)

    override fun onFileStarted() {}

    override fun onBytes(bytes: Long, writtenBytes: Long, fileBytes: Long?): ByteAmount? = currentReading(writtenBytes)

    override fun currentReading(writtenBytes: Long): ByteAmount? {
        if (totalBytes == 0L) return null
        val progress = percentBeforeCompletion(writtenBytes)
        if (!throttle.markReportIfDue(progress)) return null
        return ByteAmount.Known(progress, totalBytes)
    }

    override fun onFileCompleted(fileBytes: Long?): ByteAmount? = null

    override fun completedBytes(writtenBytes: Long): Long = totalBytes

    private fun percentBeforeCompletion(writtenBytes: Long): Int =
        (writtenBytes * 100 / totalBytes).toInt().coerceIn(0, MAX_PERCENT_BEFORE_COMPLETION)

    private companion object {
        const val MAX_PERCENT_BEFORE_COMPLETION = 99
    }
}
