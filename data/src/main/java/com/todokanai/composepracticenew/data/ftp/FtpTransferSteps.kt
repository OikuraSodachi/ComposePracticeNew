package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import java.io.InputStream
import java.io.OutputStream

internal const val TRANSFER_BUFFER_SIZE = 128 * 1024

internal suspend fun ByteProgressTracker.passingOverRestOnFailure(fileName: String, fileBytes: Long?, transfer: suspend () -> IoResult<Unit>): IoResult<Unit> {
    val mark = mark()
    val result = transfer()
    when (result) {
        is IoResult.Success, is IoResult.ConnectionLost -> Unit
        is IoResult.ItemFailed, is IoResult.PartiallyFailed -> passOverRestOfFile(mark, fileName, fileBytes)
    }
    return result
}

internal suspend fun transferResult(
    client: FtpCommandClient,
    outcome: DataCommandOutcome,
    onAcked: suspend () -> Unit
): IoResult.SingleResult<Unit> = when (outcome) {
    is DataCommandOutcome.Refused -> FtpReplyRules.dataCommandRefusal(outcome.step, client.getReplyString())
    is DataCommandOutcome.DataFailed -> IoResult.ItemFailed(FailureReason.TransferFailed(outcome.cause.message, outcome.refusal))
    is DataCommandOutcome.NotConnected -> IoResult.ItemFailed(dataConnectionFailure(outcome.cause))
    is DataCommandOutcome.Finished ->
        if (!outcome.acknowledged) FtpReplyRules.unacknowledgedTransfer(client.getReplyString())
        else {
            onAcked()
            IoResult.Done
        }
}

internal suspend inline fun pump(input: InputStream, output: OutputStream, throttle: TransferThrottle, onChunk: (Int) -> Unit) {
    val buffer = ByteArray(TRANSFER_BUFFER_SIZE)
    var bytesRead: Int
    while (input.read(buffer, 0, throttle.chunkSize()).also { bytesRead = it } != -1) {
        throttle.awaitTurn(bytesRead)
        output.write(buffer, 0, bytesRead)
        onChunk(bytesRead)
    }
}
