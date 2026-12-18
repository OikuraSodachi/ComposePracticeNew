package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteStep
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.parser.MLSxEntryParser

internal enum class FtpCommand(val step: RemoteStep) {
    CWD(RemoteStep.OPEN_FOLDER),
    RENAME(RemoteStep.RENAME),
    DELE(RemoteStep.DELETE_FILE),
    MKD(RemoteStep.MAKE_FOLDER),
    RMD(RemoteStep.REMOVE_FOLDER),
}

internal enum class FtpDataCommand(val step: RemoteStep) {
    LIST(RemoteStep.LIST_FOLDER),
    MLSD(RemoteStep.LIST_FOLDER),
    RETR(RemoteStep.DOWNLOAD),
    STOR(RemoteStep.UPLOAD),
}

internal object FtpReplyRules {

    fun isListingCompleted(replyCode: Int): Boolean = FTPReply.isPositiveCompletion(replyCode)

    fun isSystemTypeReply(replyCode: Int): Boolean = FTPReply.isPositiveCompletion(replyCode)

    fun refusal(command: FtpCommand, reply: String): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.ServerRefused(command.step, reply.trim(), mayHaveHiddenEntries(command)))

    fun dataCommandRefusal(step: RemoteStep, reply: String): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.ServerRefused(step, reply.trim()))

    fun refusedDataStepOf(command: FtpDataCommand, refusedCommand: String): RemoteStep =
        if (refusedCommand.equals(command.name, ignoreCase = true)) command.step else RemoteStep.PREPARE_TRANSFER

    fun unacknowledgedTransfer(reply: String): IoResult.ItemFailed = IoResult.ItemFailed(FailureReason.TransferUnconfirmed(reply.trim()))

    fun mlstEntrySize(replyCode: Int, replyLines: Array<String>): Long? {
        if (!FTPReply.isPositiveCompletion(replyCode)) return null
        val entryLine = replyLines.getOrNull(1)?.trimStart()?.takeIf { it.isNotEmpty() } ?: return null
        return parseMlstEntry(entryLine)?.size?.takeIf { it >= 0 }
    }

    private fun parseMlstEntry(entryLine: String): FTPFile? = try {
        MLSxEntryParser.parseEntry(entryLine)
    } catch (e: NumberFormatException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    private fun mayHaveHiddenEntries(command: FtpCommand): Boolean = when (command) {
        FtpCommand.RMD -> true
        FtpCommand.CWD, FtpCommand.RENAME, FtpCommand.DELE, FtpCommand.MKD -> false
    }
}
