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

/** 지우지 못하면 그 사실을 알린다(#431) — 쓰다 만 파일이 말없이 온전한 파일처럼 남지 않도록. @param delete 이미 없으면 아무것도 하지 않고 지우지 못하면 IOException을 던져야 한다. 지우지 못하는 경우를 테스트에서 재현하려고 넘겨받는다 */
class LeftoverDiscarder internal constructor(
    private val notices: OperationNoticeReporter,
    private val delete: (File) -> Unit
) {

    @Inject constructor(notices: OperationNoticeReporter) : this(notices, { Files.deleteIfExists(it.toPath()) })

    /** 결과로 돌려줄 수 없게 멈춘 쓰기(취소·구현 오류)에 쓴다 — 결과가 있으면 [discardInto]. */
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

    /** 입출력 실패로 멈춘 파일은 지우지 않는다 — 실패는 결과로 알리며 남은 파일의 정리는 지원 범위 밖이다(#319). [block]은 [file]의 출력을 닫고 끝나야 한다 — 열린 채로는 지우지 못한다([deletingUnlessCompleted]와 같다). */
    internal inline fun <T> deletingOnCancel(file: File, block: () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            discardReporting(file)
            throw e
        }

    /** 닫을 때 목차를 써서 멈춘 곳까지만 담고도 온전하게 열리는 형식(ZIP — 압축, #427)에 쓴다 — 그래서 입출력 실패도 지운다. [file]은 이 작업이 새로 만든 파일이어야 한다 — 기존 파일을 지우지 않도록. [block]은 예외로 끝날 때도 [file]의 출력을 닫아야 한다 — 열린 채로는 Windows에서 지우지 못하고, Android에서는 지운 뒤에도 열린 fd가 남는다. */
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
