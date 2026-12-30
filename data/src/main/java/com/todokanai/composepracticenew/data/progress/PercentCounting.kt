package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount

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

    override fun onFilePassedOver(fileBytes: Long, writtenBytes: Long): ByteAmount? = currentReading(writtenBytes)

    override fun onFileCompleted(fileBytes: Long?): ByteAmount? = null

    override fun completedBytes(writtenBytes: Long): Long = totalBytes

    private fun percentBeforeCompletion(writtenBytes: Long): Int =
        (writtenBytes * 100 / totalBytes).toInt().coerceIn(0, MAX_PERCENT_BEFORE_COMPLETION)

    private companion object {
        const val MAX_PERCENT_BEFORE_COMPLETION = 99
    }
}
