package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteStep
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.parser.MLSxEntryParser

/**
 * 응답 해석 규칙이 명령마다 다를 수 있어 [FtpReplyRules]의 행(行)이 된다.
 */
internal enum class FtpCommand(val step: RemoteStep) {
    CWD(RemoteStep.OPEN_FOLDER),
    RENAME(RemoteStep.RENAME),
    DELE(RemoteStep.DELETE_FILE),
    MKD(RemoteStep.MAKE_FOLDER),
    RMD(RemoteStep.REMOVE_FOLDER),
}

/** 데이터 연결을 열기 전의 거부가 이 명령의 거부인지 그 앞의 준비 명령의 거부인지 판정하려면([FtpReplyRules.refusedDataStepOf]) 보낸 명령을 알아야 한다. 그래서 이름은 서버에 보내는 명령 이름과 같다. */
internal enum class FtpDataCommand(val step: RemoteStep) {
    LIST(RemoteStep.LIST_FOLDER),
    MLSD(RemoteStep.LIST_FOLDER),
    RETR(RemoteStep.DOWNLOAD),
    STOR(RemoteStep.UPLOAD),
}

/** 응답 코드 해석과 명령별 예외 규칙은 여기에만 둔다(RFC 959 응답 분류 기준). 서버가 보낸 거부 응답(4xx·5xx)은 응답을 끝까지 읽은 것이므로 제어 채널이 살아 있다. */
internal object FtpReplyRules {

    /** 거부 응답(4xx·5xx)을 빈 목록으로 보면 조회 실패가 빈 폴더로 보인다. RFC 959에서 450은 "file unavailable" 일시 거부이며 빈 목록이라는 뜻이 없다(#259). 열지 못한 폴더를 2xx로 답하는 서버(vsftpd의 "226 Transfer done (but failed to open directory)")는 응답 코드로 구분할 수 없다(#266). 판별 기준(2xx)은 [isSystemTypeReply]와 같지만, 명령마다 해석을 따로 정하는 규칙표이므로 별도 규칙으로 둔다. */
    fun isListingCompleted(replyCode: Int): Boolean = FTPReply.isPositiveCompletion(replyCode)

    /**
     * SYST 응답이 서버의 시스템 종류를 알려준 것인지 판별한다.
     * RFC 959는 215를 정하지만 다른 2xx로 답하는 서버가 있어 commons-net처럼 2xx 전체를 받아들인다.
     * 거부(4xx·5xx)는 서버가 시스템 종류를 알려주지 않은 것이다.
     * @return 시스템 종류를 알려줬으면 true
     */
    fun isSystemTypeReply(replyCode: Int): Boolean = FTPReply.isPositiveCompletion(replyCode)

    fun refusal(command: FtpCommand, reply: String): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.ServerRefused(command.step, reply.trim(), mayHaveHiddenEntries(command)))

    fun dataCommandRefusal(step: RemoteStep, reply: String): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.ServerRefused(step, reply.trim()))

    /**
     * 데이터 연결을 여는 동안 보내는 명령은 준비 명령(PASV·EPSV·REST)과 데이터 명령 자신뿐이므로, 거부된 명령이 [command]가 아니면 준비 명령이 거부된 것이다.
     */
    fun refusedDataStepOf(command: FtpDataCommand, refusedCommand: String): RemoteStep =
        if (refusedCommand.equals(command.name, ignoreCase = true)) command.step else RemoteStep.PREPARE_TRANSFER

    fun unacknowledgedTransfer(reply: String): IoResult.ItemFailed = IoResult.ItemFailed(FailureReason.TransferUnconfirmed(reply.trim()))

    /** 항목 줄은 응답의 둘째 줄이며 공백으로 시작한다(RFC 3659 §7.2). */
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

    /**
     * 목록에 보이지 않는 항목이 남아 거부됐을 수 있는 명령인지 판별한다. 서버 응답만으로는 원인을 알 수 없어 가능성으로 알린다.
     * RMD는 목록에서 본 하위 항목을 모두 지운 뒤에만 보내지만, 목록에 없는 숨긴 항목([FtpListingReader.identifiedListing])이 남아 거부됐을 수 있다.
     * 거부 응답은 권한 없음과 비어 있지 않음을 구분하지 않는다.
     * @return 숨은 항목이 남아 거부됐을 수 있으면 true
     */
    private fun mayHaveHiddenEntries(command: FtpCommand): Boolean = when (command) {
        FtpCommand.RMD -> true
        FtpCommand.CWD, FtpCommand.RENAME, FtpCommand.DELE, FtpCommand.MKD -> false
    }
}
