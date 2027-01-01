package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.testviews.*
import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.CurrentFile
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.ProgressPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ByteProgressTrackerTest {

    private val reports = mutableListOf<ProgressPhase>()
    private var now = 0L

    @Test
    fun `전체 크기를 알면 누적 바이트의 퍼센트를 보고한다`() {
        val tracker = ByteProgressTracker(totalBytes = 200, totalFileCount = 1, onProgress = { reports += it })

        tracker.startFile()
        tracker.addBytes(50, "a", 200)

        assertEquals(
            ProgressPhase.Bytes(ByteAmount.Known(25, 200), writtenBytes = 50, passedOverBytes = 0, fileIndex = 1, fileCount = 1, currentFile = CurrentFile("a", 200)),
            reports.single()
        )
    }

    @Test
    fun `넘어간 바이트는 진행에 더하되 따로 세고, 이미 옮긴 몫은 넘어간 것으로 세지 않는다`() {
        val tracker = knownTotalTracker(totalBytes = 200, totalFileCount = 2)

        tracker.passOverBytes(100, "skipped")
        val mark = tracker.mark()
        tracker.startFile()
        tracker.addBytes(40, "failed", 100)
        tracker.catchUp(mark, fileCount = 1, bytes = 100, fileName = "failed")

        assertEquals(listOf(100L, 140L, 200L), reports.map { it.asBytes().writtenBytes })
        assertEquals(listOf(100L, 100L, 160L), reports.map { it.asBytes().passedOverBytes })
    }

    @Test
    fun `처리한 바이트 없이도 보고 간격이 지나면 지금 진행을 다시 보고한다`() {
        val tracker = knownTotalTracker(totalBytes = 200, totalFileCount = 1)
        tracker.startFile()
        tracker.addBytes(50, "a", 200)

        tracker.reportCurrent("b", 30)
        now += INTERVAL
        tracker.reportCurrent("b", 30)

        assertEquals(listOf(25, 25), reports.map { it.asKnown().percent })
        assertEquals(listOf(50L, 50L), reports.map { it.asBytes().writtenBytes })
        assertEquals(listOf("a", "b"), reports.map { it.asBytes().currentFile?.name })
    }

    @Test
    fun `전체 크기를 모르면 진행률과 전체 크기 없이 누적 바이트와 파일 순번을 보고한다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2)

        tracker.startFile()
        tracker.addBytes(1_000, "a", null)

        val state = reports.single().asBytes()
        state.asPartlyUnknown()
        assertEquals(1_000L, state.writtenBytes)
        assertEquals(1, state.fileIndex)
        assertEquals(2, state.fileCount)
    }

    @Test
    fun `전체 크기를 모르면 바이트가 아무리 늘어도 시간 간격마다 계속 보고한다`() {
        val tracker = unknownTotalTracker(totalFileCount = 1)
        tracker.startFile()

        tracker.addBytes(10, "a", null)
        tracker.addBytes(10, "a", null)
        now += INTERVAL
        tracker.addBytes(1_000_000, "a", null)

        assertEquals(listOf(10L, 1_000_020L), reports.map { it.asBytes().writtenBytes })
        reports.forEach { it.asPartlyUnknown() }
    }

    @Test
    fun `전체 크기를 몰라도 작업을 마치면 받은 바이트를 전체로 100%를 보고한다`() {
        val tracker = unknownTotalTracker(totalFileCount = 1)
        tracker.startFile()
        tracker.addBytes(30, "a", null)
        tracker.onFileCompleted("a", null)

        tracker.reportComplete()

        val last = reports.last().asBytes()
        assertEquals(ByteAmount.Known(100, 30), last.amount)
        assertEquals(30L, last.writtenBytes)
    }

    @Test
    fun `전체 크기를 모르면 크기를 아는 파일과 모르는 파일의 몫을 나눠 보고한다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2, knownBytes = 100, unknownFileCount = 1)

        tracker.startFile()
        tracker.addBytes(100, "known", 100)
        tracker.onFileCompleted("known", 100)
        now += INTERVAL
        tracker.startFile()
        tracker.addBytes(500, "unknown", null)

        assertEquals(KnownSizeProgress(100, 100, 0, 1, 0), reports.first().asPartlyUnknown().knownSize)
        assertEquals(KnownSizeProgress(100, 100, 100, 1, 500), reports.last().asPartlyUnknown().knownSize)
        assertEquals(600L, reports.last().asBytes().writtenBytes)
    }

    @Test
    fun `크기를 아는 파일의 확정은 보고 간격을 기다리지 않고 바로 보고한다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2, knownBytes = 4, unknownFileCount = 1)

        tracker.startFile()
        tracker.addBytes(4, "known", 4)
        tracker.onFileCompleted("known", 4)

        assertEquals(KnownSizeProgress(4, 4, 4, 1, 0), reports.last().asPartlyUnknown().knownSize)
        assertEquals(2, reports.size)
    }

    @Test
    fun `전체 크기가 0이면 진행 중 퍼센트를 내지 않고 완료 때 0바이트로 100%를 보고한다`() {
        val tracker = ByteProgressTracker(totalBytes = 0, totalFileCount = 1, onProgress = { reports += it })

        tracker.startFile()
        tracker.addBytes(5, "grown", 0)
        tracker.reportComplete()

        assertEquals(listOf(ByteAmount.Known(100, 0)), reports.map { it.asBytes().amount })
    }

    @Test
    fun `처리할 파일이 없는 작업도 작업 완료 때 100%를 보고한다`() {
        val tracker = ByteProgressTracker(totalBytes = 0, totalFileCount = 0, onProgress = { reports += it })

        tracker.reportComplete()

        assertEquals(ProgressPhase.Bytes(ByteAmount.Known(100, 0), writtenBytes = 0, passedOverBytes = 0, fileIndex = 0, fileCount = 0, currentFile = null), reports.single())
    }

    @Test
    fun `전체 크기를 알면 마지막 파일을 마쳐도 100%를 보고하지 않고 작업 완료 때 보고한다`() {
        val tracker = knownTotalTracker(totalBytes = 10, totalFileCount = 1)

        tracker.startFile()
        tracker.addBytes(10, "a", 10)
        tracker.onFileCompleted("a", 10)
        assertEquals(listOf(99), reports.map { it.asKnown().percent })

        tracker.reportComplete()
        assertEquals(listOf(99, 100), reports.map { it.asKnown().percent })
    }

    @Test
    fun `전체 크기를 모르면 마지막 파일을 마쳐도 100%를 보고하지 않는다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2, knownBytes = 4, unknownFileCount = 1)

        tracker.startFile()
        tracker.addBytes(4, "known", 4)
        tracker.onFileCompleted("known", 4)
        now += INTERVAL
        tracker.startFile()
        tracker.addBytes(2, "unknown", null)
        tracker.onFileCompleted("unknown", null)

        assertEquals(3, reports.size)
        reports.forEach { it.asPartlyUnknown() }
    }

    @Test
    fun `크기 정보보다 많이 처리해도 완료 전에는 99까지만 보고하고 누적 바이트는 계속 보고한다`() {
        val tracker = knownTotalTracker(totalBytes = 10, totalFileCount = 1)

        tracker.startFile()
        tracker.addBytes(30, "grown", 10)
        now += INTERVAL
        tracker.addBytes(30, "grown", 10)

        assertEquals(listOf(99, 99), reports.map { it.asKnown().percent })
        assertEquals(listOf(30L, 60L), reports.map { it.asBytes().writtenBytes })
    }

    @Test
    fun `전체 크기를 알면 퍼센트가 그대로여도 보고 간격이 지나면 누적 바이트를 다시 보고한다`() {
        val tracker = knownTotalTracker(totalBytes = 1_000, totalFileCount = 1)

        tracker.startFile()
        tracker.addBytes(1, "a", 1_000)
        tracker.addBytes(1, "a", 1_000)
        now += INTERVAL
        tracker.addBytes(1, "a", 1_000)

        assertEquals(listOf(1L, 3L), reports.map { it.asBytes().writtenBytes })
        assertEquals(listOf(0, 0), reports.map { it.asKnown().percent })
    }

    @Test
    fun `전체 크기를 알면 시작 상태를 0%로 보고한다`() {
        knownTotalTracker(totalBytes = 10, totalFileCount = 2).reportStart()

        assertEquals(
            ProgressPhase.Bytes(ByteAmount.Known(0, 10), writtenBytes = 0, passedOverBytes = 0, fileIndex = 0, fileCount = 2, currentFile = null),
            reports.single()
        )
    }

    @Test
    fun `전체 크기를 모르면 시작 상태를 퍼센트 없이 크기를 아는 부분의 진행으로 보고한다`() {
        unknownTotalTracker(totalFileCount = 2, knownBytes = 4, unknownFileCount = 1).reportStart()

        assertEquals(KnownSizeProgress(4, 0, 0, 1, 0), reports.single().asPartlyUnknown().knownSize)
    }

    @Test
    fun `모순된 전체 크기는 만들 때 거부한다`() {
        assertThrows(IllegalArgumentException::class.java) { TransferTotal.Known(-1) }
        assertThrows(IllegalArgumentException::class.java) { TransferTotal.Partial(knownBytes = 10, unknownFileCount = 0) }
        assertThrows(IllegalArgumentException::class.java) { TransferTotal.Partial(knownBytes = -1, unknownFileCount = 1) }
    }

    @Test
    fun `크기를 모르는 파일이 섞이면 실패한 파일의 남은 몫을 넘겨 크기를 아는 부분의 끝난 몫으로 센다`() {
        val tracker = unknownTotalTracker(totalFileCount = 3, knownBytes = 8, unknownFileCount = 1)

        val mark = tracker.mark()
        tracker.startFile()
        tracker.addBytes(3, "failed", 4)
        now += INTERVAL
        tracker.passOverRestOfFile(mark, "failed", 4)
        now += INTERVAL
        tracker.startFile()
        tracker.addBytes(2, "next", 4)

        assertEquals(KnownSizeProgress(8, 3, 0, 1, 0), reports[0].asPartlyUnknown().knownSize)
        assertEquals(KnownSizeProgress(8, 4, 4, 1, 0), reports[1].asPartlyUnknown().knownSize)
        assertEquals(1L, reports[1].asBytes().passedOverBytes)
        assertEquals(KnownSizeProgress(8, 6, 4, 1, 0), reports[2].asPartlyUnknown().knownSize)
        assertEquals(listOf(1, 1, 2), reports.map { it.asBytes().fileIndex })
    }

    @Test
    fun `크기를 모르는 파일이 실패하면 파일 번호만 넘기고 바이트는 더하지 않는다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2, knownBytes = 4, unknownFileCount = 1)

        tracker.passOverRestOfFile(tracker.mark(), "failed", null)
        tracker.startFile()
        tracker.addBytes(4, "next", 4)

        assertEquals(KnownSizeProgress(4, 4, 0, 1, 0), reports.single().asPartlyUnknown().knownSize)
        assertEquals(2, reports.single().asBytes().fileIndex)
        assertEquals(0L, reports.single().asBytes().passedOverBytes)
    }

    @Test
    fun `완료된 파일은 받은 바이트가 알려진 크기보다 적어도 알려진 크기 전부로 센다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2, knownBytes = 100, unknownFileCount = 1)

        tracker.startFile()
        tracker.addBytes(40, "shrunk", 100)
        tracker.onFileCompleted("shrunk", 100)
        now += INTERVAL
        tracker.startFile()
        tracker.addBytes(10, "unknown", null)

        assertEquals(KnownSizeProgress(100, 100, 100, 1, 10), reports.last().asPartlyUnknown().knownSize)
    }

    @Test
    fun `목록 조회 뒤 커진 파일은 아는 부분에 알려진 크기까지만 센다`() {
        val tracker = unknownTotalTracker(totalFileCount = 2, knownBytes = 100, unknownFileCount = 1)

        tracker.startFile()
        tracker.addBytes(80, "grown", 100)
        tracker.addBytes(80, "grown", 100)
        now += INTERVAL
        tracker.addBytes(80, "grown", 100)

        assertEquals(100L, reports.last().asPartlyUnknown().knownSize.knownWrittenBytes)
        assertEquals(0L, reports.last().asPartlyUnknown().knownSize.unknownWrittenBytes)
        assertEquals(240L, reports.last().asBytes().writtenBytes)
    }

    @Test
    fun `기준점 뒤로 모자란 몫만 넘기고 이미 센 파일과 바이트는 다시 세지 않는다`() {
        val tracker = ByteProgressTracker(totalBytes = 400, totalFileCount = 4, onProgress = { reports += it })
        val mark = tracker.mark()
        tracker.startFile()
        tracker.addBytes(50, "a", 200)

        tracker.catchUp(mark, fileCount = 2, bytes = 300, fileName = "dir")

        val last = reports.last().asBytes()
        assertEquals(75, last.asKnown().percent)
        assertEquals(300L, last.writtenBytes)
        assertEquals(2, last.fileIndex)
    }

    @Test
    fun `크기를 모르는 파일이 섞이면 건너뛴 파일은 크기를 아는 부분의 끝난 몫으로 센다`() {
        val tracker = unknownTotalTracker(totalFileCount = 3, knownBytes = 8, unknownFileCount = 1)

        tracker.passOverFile("skipped", 4)
        tracker.startFile()
        tracker.onFileCompleted("received", 4)

        assertEquals(KnownSizeProgress(8, 4, 4, 1, 0), reports[0].asPartlyUnknown().knownSize)
        assertEquals(4L, reports[0].asBytes().passedOverBytes)
        assertEquals(KnownSizeProgress(8, 8, 8, 1, 0), reports[1].asPartlyUnknown().knownSize)
    }

    private fun unknownTotalTracker(totalFileCount: Int, knownBytes: Long = 0, unknownFileCount: Int = totalFileCount) = ByteProgressTracker(
        total = TransferTotal.Partial(knownBytes, unknownFileCount),
        totalFileCount = totalFileCount,
        onProgress = { reports += it },
        throttle = ProgressThrottle(intervalNanos = INTERVAL, now = { now })
    )

    private fun knownTotalTracker(totalBytes: Long, totalFileCount: Int) = ByteProgressTracker(
        total = TransferTotal.Known(totalBytes),
        totalFileCount = totalFileCount,
        onProgress = { reports += it },
        throttle = ProgressThrottle(intervalNanos = INTERVAL, now = { now })
    )

    private companion object {
        const val INTERVAL = 1_000L
    }
}
