package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.CurrentFile
import com.todokanai.composepracticenew.model.ProgressPhase
import java.io.InputStream
import java.io.OutputStream

/** 단일 파일도 파일 하나짜리 작업으로 보고 생성 옵션을 두지 않는다 — 모든 작업이 같은 규칙을 따르도록. 크기를 아는 부분의 진행은 [onFileCompleted]의 확정으로만 쌓이므로, 시작한 파일을 성공적으로 마친 쪽은 반드시 알린다. 100%는 [reportComplete]에서만 낸다 — 마지막 순번 파일을 마쳤어도 앞선 파일이 실패했을 수 있다. */
class ByteProgressTracker internal constructor(
    total: TransferTotal,
    private val totalFileCount: Int,
    private val onProgress: (ProgressPhase) -> Unit,
    throttle: ProgressThrottle = ProgressThrottle()
) {
    internal constructor(
        totalBytes: Long,
        totalFileCount: Int,
        onProgress: (ProgressPhase) -> Unit
    ) : this(TransferTotal.Known(totalBytes), totalFileCount, onProgress)

    private val counting: ProgressCounting = when (total) {
        is TransferTotal.Known -> PercentCounting(total, throttle)
        is TransferTotal.Partial -> KnownSizeCounting(total, throttle)
    }
    private var writtenBytes = 0L
    private var fileIndex = 0

    fun reportStart() {
        onProgress(ProgressPhase.Bytes(counting.startReading(), writtenBytes = 0, fileIndex = 0, fileCount = totalFileCount, currentFile = null))
    }

    fun startFile() {
        fileIndex++
        counting.onFileStarted()
    }

    fun skipFiles(count: Int) { fileIndex += count }

    fun mark(): ProgressMark = ProgressMark(fileIndex, writtenBytes)

    /** 처리하지 않은 항목(건너뛰기, 도중에 실패한 항목의 남은 부분)의 몫을 넘겨 진행이 멈춘 채 남지 않도록 쓴다. */
    fun catchUp(mark: ProgressMark, fileCount: Int, bytes: Long, fileName: String) {
        skipFiles((fileCount - (fileIndex - mark.fileIndex)).coerceAtLeast(0))
        addBytes((bytes - (writtenBytes - mark.writtenBytes)).coerceAtLeast(0), fileName, fileBytes = null)
    }

    fun addBytes(bytes: Long, fileName: String, fileBytes: Long?) {
        writtenBytes += bytes
        counting.onBytes(bytes, writtenBytes, fileBytes)?.let { onProgress(stateOf(it, fileName, fileBytes)) }
    }

    /** 바이트를 내지 않고 일하는 동안(라이브러리가 건너뛴 항목을 출력 없이 푸는 동안 등)에도 보고가 이어져 작업 취소가 듣도록 쓴다. */
    fun reportCurrent(fileName: String, fileBytes: Long?) {
        counting.currentReading(writtenBytes)?.let { onProgress(stateOf(it, fileName, fileBytes)) }
    }

    fun pump(input: InputStream, output: OutputStream, fileName: String, fileBytes: Long?) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var read = input.read(buffer)
        while (read != -1) {
            output.write(buffer, 0, read)
            addBytes(read.toLong(), fileName, fileBytes)
            read = input.read(buffer)
        }
    }

    fun onFileCompleted(fileName: String, fileBytes: Long?) {
        counting.onFileCompleted(fileBytes)?.let { onProgress(stateOf(it, fileName, fileBytes)) }
    }

    fun reportComplete() {
        val completed = counting.completedBytes(writtenBytes)
        onProgress(ProgressPhase.Bytes(ByteAmount.Known(100, completed), writtenBytes = completed, fileIndex = totalFileCount, fileCount = totalFileCount, currentFile = null))
    }

    private fun stateOf(amount: ByteAmount, fileName: String, fileBytes: Long?) = ProgressPhase.Bytes(
        amount = amount,
        writtenBytes = writtenBytes,
        fileIndex = fileIndex,
        fileCount = totalFileCount,
        currentFile = CurrentFile(fileName, fileBytes)
    )
}

class ProgressMark internal constructor(internal val fileIndex: Int, internal val writtenBytes: Long)
