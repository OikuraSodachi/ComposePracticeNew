package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.KnownSizeProgress

/** 퍼센트를 지어내지 않는다. 크기를 아는 부분의 합과 파일마다의 크기는 목록 조회 시점의 값이라, 그 뒤 크기가 바뀐 파일은 받는 중에는 그 파일의 몫이 실제와 어긋날 수 있다(줄어든 파일은 알려진 크기에 닿지 않고, 커진 파일은 알려진 크기를 넘는 바이트를 세지 않는다). */
internal class KnownSizeCounting(
    private val total: TransferTotal.Partial,
    private val throttle: ProgressThrottle
) : ProgressCounting {

    private var completedKnownBytes = 0L
    /** 확정 전이므로 완료 응답이 없으면 다음 파일에서 버린다. */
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

    /** 크기를 아는 파일의 확정은 파일마다 한 번이므로 [throttle]을 거치지 않고 바로 보고한다 — 다음 청크를 기다리면 확정이 늦게 보인다. */
    override fun onFileCompleted(fileBytes: Long?): ByteAmount? {
        currentFileKnownBytes = 0
        if (fileBytes == null) return null
        completedKnownBytes += fileBytes
        return reading()
    }

    /** 합계를 몰랐으므로 실제로 처리한 누적 바이트가 전체다. */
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
