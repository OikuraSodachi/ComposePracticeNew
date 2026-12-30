package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.KnownSizeProgress

internal class KnownSizeCounting(
    private val total: TransferTotal.Partial,
    private val throttle: ProgressThrottle
) : ProgressCounting {

    private var completedKnownBytes = 0L
    private var currentFileKnownBytes = 0L
    private var unknownWrittenBytes = 0L

    override fun startReading(): ByteAmount = reading()

    override fun onFileStarted() {
        currentFileKnownBytes = 0
    }

    override fun onBytes(bytes: Long, writtenBytes: Long, fileBytes: Long?): ByteAmount? {
        if (fileBytes == null) {
            unknownWrittenBytes += bytes
        } else {
            currentFileKnownBytes = (currentFileKnownBytes + bytes).coerceAtMost(fileBytes)
        }
        return currentReading(writtenBytes)
    }

    override fun currentReading(writtenBytes: Long): ByteAmount? {
        if (!throttle.markReportIfDue(null)) return null
        return reading()
    }

    override fun onFilePassedOver(fileBytes: Long, writtenBytes: Long): ByteAmount? {
        settleFile(fileBytes)
        return currentReading(writtenBytes)
    }

    override fun onFileCompleted(fileBytes: Long?): ByteAmount? {
        settleFile(fileBytes ?: 0)
        return if (fileBytes == null) null else reading()
    }

    private fun settleFile(knownBytes: Long) {
        currentFileKnownBytes = 0
        completedKnownBytes += knownBytes
    }

    override fun completedBytes(writtenBytes: Long): Long = writtenBytes

    private fun reading() = ByteAmount.PartlyUnknown(snapshot())

    private fun snapshot() = KnownSizeProgress(
        knownTotalBytes = total.knownBytes,
        knownWrittenBytes = completedKnownBytes + currentFileKnownBytes,
        knownCompletedBytes = completedKnownBytes,
        unknownFileCount = total.unknownFileCount,
        unknownWrittenBytes = unknownWrittenBytes
    )
}
