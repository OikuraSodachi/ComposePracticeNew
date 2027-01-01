package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.CurrentFile
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.repository.ProgressListener
import java.io.InputStream
import java.io.OutputStream

class ByteProgressTracker internal constructor(
    total: TransferTotal,
    private val totalFileCount: Int,
    private val onProgress: ProgressListener,
    throttle: ProgressThrottle = ProgressThrottle()
) {
    internal constructor(
        totalBytes: Long,
        totalFileCount: Int,
        onProgress: ProgressListener
    ) : this(TransferTotal.Known(totalBytes), totalFileCount, onProgress)

    private val counting: ProgressCounting = when (total) {
        is TransferTotal.Known -> PercentCounting(total, throttle)
        is TransferTotal.Partial -> KnownSizeCounting(total, throttle)
    }
    private var writtenBytes = 0L
    private var passedOverBytes = 0L
    private var fileIndex = 0

    val hasFilesLeft: Boolean get() = fileIndex < totalFileCount

    fun reportStart() {
        onProgress(ProgressPhase.Bytes(counting.startReading(), writtenBytes = 0, passedOverBytes = 0, fileIndex = 0, fileCount = totalFileCount, currentFile = null))
    }

    fun startFile() {
        fileIndex++
    }

    fun skipFiles(count: Int) { fileIndex += count }

    fun mark(): ProgressMark = ProgressMark(fileIndex, writtenBytes)

    fun catchUp(mark: ProgressMark, fileCount: Int, bytes: Long, fileName: String) {
        skipFiles(filesLeftSince(mark, fileCount))
        passOverBytes(bytesLeftSince(mark, bytes), fileName)
    }

    private fun filesLeftSince(mark: ProgressMark, fileCount: Int): Int = (fileCount - (fileIndex - mark.fileIndex)).coerceAtLeast(0)

    private fun bytesLeftSince(mark: ProgressMark, bytes: Long): Long = (bytes - (writtenBytes - mark.writtenBytes)).coerceAtLeast(0)

    fun passOverBytes(bytes: Long, fileName: String, fileBytes: Long? = null) {
        passedOverBytes += bytes
        countBytes(bytes, fileName, fileBytes)?.let(onProgress::afterItem)
    }

    fun passOverFile(fileName: String, fileBytes: Long?) = passOverRestOfFile(mark(), fileName, fileBytes)

    fun passOverRestOfFile(mark: ProgressMark, fileName: String, fileBytes: Long?) {
        skipFiles(filesLeftSince(mark, fileCount = 1))
        if (fileBytes == null) return
        val restBytes = bytesLeftSince(mark, fileBytes)
        writtenBytes += restBytes
        passedOverBytes += restBytes
        counting.onFilePassedOver(fileBytes, writtenBytes)?.let { onProgress.afterItem(stateOf(it, fileName, fileBytes = null)) }
    }

    fun addBytes(bytes: Long, fileName: String, fileBytes: Long?) {
        countBytes(bytes, fileName, fileBytes)?.let(onProgress::invoke)
    }

    private fun countBytes(bytes: Long, fileName: String, fileBytes: Long?): ProgressPhase? {
        writtenBytes += bytes
        return counting.onBytes(bytes, writtenBytes, fileBytes)?.let { stateOf(it, fileName, fileBytes) }
    }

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
        counting.onFileCompleted(fileBytes)?.let { onProgress.afterItem(stateOf(it, fileName, fileBytes)) }
    }

    fun reportComplete() = onProgress.afterItem(completedState())

    fun reportReadyToCommit() = onProgress(completedState())

    private fun completedState(): ProgressPhase {
        val completed = counting.completedBytes(writtenBytes)
        return ProgressPhase.Bytes(ByteAmount.Known(100, completed), writtenBytes = completed, passedOverBytes = passedOverBytes, fileIndex = totalFileCount, fileCount = totalFileCount, currentFile = null)
    }

    private fun stateOf(amount: ByteAmount, fileName: String, fileBytes: Long?) = ProgressPhase.Bytes(
        amount = amount,
        writtenBytes = writtenBytes,
        passedOverBytes = passedOverBytes,
        fileIndex = fileIndex,
        fileCount = totalFileCount,
        currentFile = CurrentFile(fileName, fileBytes)
    )
}

class ProgressMark internal constructor(internal val fileIndex: Int, internal val writtenBytes: Long)
