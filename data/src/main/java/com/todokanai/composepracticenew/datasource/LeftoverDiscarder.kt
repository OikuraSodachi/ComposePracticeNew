package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.LeftoverCause
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import javax.inject.Inject

class LeftoverDiscarder internal constructor(
    private val notices: OperationNoticeReporter,
    private val delete: (File) -> Unit
) {

    @Inject constructor(notices: OperationNoticeReporter) : this(notices, { Files.deleteIfExists(it.toPath()) })

    fun discardReporting(file: File) {
        val error = removalErrorOf(file) ?: return
        notices.report(NoticeMessage.Leftover(file.path, LeftoverCause.LocalRemovalFailed(ioFailureReasonOf(error))))
    }

    fun discardInto(file: File, failure: IoResult.Failure): IoResult.Failure {
        val removal = ioFailureReasonOf(removalErrorOf(file) ?: return failure)
        return when (failure) {
            is IoResult.ItemFailed -> IoResult.ItemFailed(FailureReason.LeftoverNotRemoved(failure.reason, removal))
            is IoResult.ConnectionLost -> IoResult.ConnectionLost(FailureReason.LeftoverNotRemoved(failure.reason, removal))
            is IoResult.PartiallyFailed -> IoResult.PartiallyFailed(failure.failures + FailedItem("", FailureReason.LeftoverNotRemoved(null, removal)))
        }
    }

    internal inline fun <T> deletingOnCancel(file: File, block: () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            discardReporting(file)
            throw e
        }

    internal inline fun <T> deletingUnlessCompleted(file: File, block: () -> T): IoResult<T> {
        val result = try {
            localIo { IoResult.Success(block()) }
        } catch (e: Throwable) {
            discardReporting(file)
            throw e
        }
        return when (result) {
            is IoResult.Success -> result
            is IoResult.Failure -> discardInto(file, result)
        }
    }

    private fun removalErrorOf(file: File): IOException? =
        try {
            delete(file)
            null
        } catch (e: IOException) {
            e
        }
}
