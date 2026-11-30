package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteStep
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.parser.MLSxEntryParser

/**
 * 이 앱이 보내는, 데이터 연결을 쓰지 않는 FTP 명령. 응답 해석 규칙이 명령마다 다를 수 있어 [FtpReplyRules]의 행(行)이 된다.
 * 데이터 연결을 쓰는 명령은 [FtpDataCommand]다.
 * @param step 이 명령이 하는 원격 작업 단계(실패 원인에 담는다)
 */
internal enum class FtpCommand(val step: RemoteStep) {
    CWD(RemoteStep.OPEN_FOLDER),
    RENAME(RemoteStep.RENAME),
    DELE(RemoteStep.DELETE_FILE),
    MKD(RemoteStep.MAKE_FOLDER),
    RMD(RemoteStep.REMOVE_FOLDER),
}

/**
 * 이 앱이 보내는, 데이터 연결을 쓰는 FTP 명령. [DataCommandRunner]는 이 명령만 실행한다.
 * 데이터 연결을 열기 전의 거부가 이 명령의 거부인지 그 앞의 준비 명령의 거부인지 판정하려면([FtpReplyRules.refusedDataStepOf]) 보낸 명령을 알아야 하기 때문이다.
 * 이름은 서버에 보내는 명령 이름과 같다.
 * @param step 이 명령이 하는 원격 작업 단계(실패 원인에 담는다)
 */
internal enum class FtpDataCommand(val step: RemoteStep) {
    LIST(RemoteStep.LIST_FOLDER),
    MLSD(RemoteStep.LIST_FOLDER),
    RETR(RemoteStep.DOWNLOAD),
    STOR(RemoteStep.UPLOAD),
}

/**
 * FTP 서버 응답을 결과로 해석하는 단일 규칙표. 응답 코드 해석과 명령별 예외 규칙은 여기에만 둔다(RFC 959 응답 분류 기준).
 * 서버가 보낸 거부 응답(4xx·5xx)은 응답을 끝까지 읽은 것이므로 제어 채널이 살아 있다 — 이 항목만 실패([IoResult.ItemFailed])이고 세션은 유지한다.
 * 응답을 읽지 못한 실패(연결 닫힘·421·타임아웃)는 commons-net이 예외로 던지며, [FtpSession.withConnectedClient] 한 곳이 연결 끊김으로 분류한다.
 */
internal object FtpReplyRules {

    /**
     * 목록 조회 명령(LIST·MLSD)의 마지막 응답이 목록을 끝까지 보냈다는 뜻인지 판별한다.
     * 거부 응답(4xx·5xx)은 명령과 무관하게 이 조회의 실패다 — 빈 목록으로 보면 조회 실패가 빈 폴더로 보인다.
     * 지원 범위는 빈 디렉터리에 빈 목록과 226으로 답하는 서버다. RFC 959에서 450은 "file unavailable" 일시 거부이며 빈 목록이라는 뜻이 없다(#259)
     * ("450 No files found"는 NLST·글롭 조회에 일치하는 항목이 없다는 응답이다(ProFTPD). 이 앱은 디렉터리로 이동한 뒤 인자 없는 LIST만 보낸다).
     * 2xx로 끝난 빈 목록은 빈 폴더로 본다. 열지 못한 폴더를 2xx로 답하는 서버(vsftpd의 "226 Transfer done (but failed to open directory)")는
     * 응답 코드로 구분할 수 없다(#266).
     * 판별 기준(2xx)은 [isSystemTypeReply]와 같지만, 명령마다 해석을 따로 정하는 규칙표이므로 별도 규칙으로 둔다.
     * @param replyCode 서버의 마지막 응답 코드
     * @return 목록을 끝까지 보냈으면(2xx) true
     */
    fun isListingCompleted(replyCode: Int): Boolean = FTPReply.isPositiveCompletion(replyCode)

    /**
     * SYST 응답이 서버의 시스템 종류를 알려준 것인지 판별한다.
     * RFC 959는 215를 정하지만 다른 2xx로 답하는 서버가 있어 commons-net처럼 2xx 전체를 받아들인다.
     * 거부(4xx·5xx)는 서버가 시스템 종류를 알려주지 않은 것이다.
     * @param replyCode SYST의 응답 코드
     * @return 시스템 종류를 알려줬으면 true
     */
    fun isSystemTypeReply(replyCode: Int): Boolean = FTPReply.isPositiveCompletion(replyCode)

    /**
     * [command]를 서버가 거부한 마지막 응답을 이 항목만의 실패로 만든다.
     * @param command 거부된 명령
     * @param reply 서버가 보낸 거부 응답 문자열
     * @return 서버 응답을 원인으로 담은 실패
     */
    fun refusal(command: FtpCommand, reply: String): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.ServerRefused(command.step, reply.trim(), mayHaveHiddenEntries(command)))

    /**
     * 데이터 연결을 쓰는 명령의 거부(데이터 연결을 열기 전의 거부 [DataCommandOutcome.Refused], 목록 조회의 거부 완료 응답)를 이 항목만의 실패로 만든다.
     * @param step 거부된 단계. 데이터 연결을 열기 전의 거부면 [refusedDataStepOf]로 정한 단계다
     * @param reply 서버가 보낸 거부 응답 문자열
     * @return 거부된 단계와 서버 응답을 원인으로 담은 실패
     */
    fun dataCommandRefusal(step: RemoteStep, reply: String): IoResult.ItemFailed =
        IoResult.ItemFailed(FailureReason.ServerRefused(step, reply.trim()))

    /**
     * 데이터 연결을 열기 전의 거부가 어느 단계의 거부인지 정한다.
     * 데이터 연결을 여는 동안 보내는 명령은 준비 명령(PASV·EPSV·REST)과 데이터 명령 자신뿐이므로(commons-net `FTPClient._openDataConnection_`),
     * 거부된 명령이 [command]가 아니면 준비 명령이 거부된 것이다.
     * @param command 실행한 데이터 명령
     * @param refusedCommand 서버가 거부한 명령 이름([FtpCommandClient.lastSentCommand])
     * @return 데이터 명령이 거부됐으면 그 명령의 단계, 준비 명령이 거부됐으면 데이터 연결 준비
     */
    fun refusedDataStepOf(command: FtpDataCommand, refusedCommand: String): RemoteStep =
        if (refusedCommand.equals(command.name, ignoreCase = true)) command.step else RemoteStep.PREPARE_TRANSFER

    /**
     * 데이터를 다 주고받았지만 서버가 완료를 확인하지 않은 전송을 이 항목만의 실패로 만든다.
     * @param reply 서버가 보낸 완료 응답 문자열
     * @return 서버 응답을 원인으로 담은 실패
     */
    fun unacknowledgedTransfer(reply: String): IoResult.ItemFailed = IoResult.ItemFailed(FailureReason.TransferUnconfirmed(reply.trim()))

    /**
     * MLST 응답에서 파일 크기를 읽는다. 항목 줄은 응답의 둘째 줄이며 공백으로 시작한다(RFC 3659 §7.2).
     * 서버가 거부했거나 항목 줄이 없거나 해석할 수 없는 값(숫자가 아닌 size, 짧은 unix.mode 등 commons-net 해석기가 예외를 던지는 값)이면 크기를 모른다.
     * @param replyCode MLST의 응답 코드
     * @param replyLines 응답을 끝까지 읽은 MLST 응답 줄
     * @return 파일 크기(bytes), 알 수 없으면 -1
     */
    fun mlstEntrySize(replyCode: Int, replyLines: Array<String>): Long {
        if (!FTPReply.isPositiveCompletion(replyCode)) return -1L
        val entryLine = replyLines.getOrNull(1)?.trimStart()?.takeIf { it.isNotEmpty() } ?: return -1L
        return parseMlstEntry(entryLine)?.size?.takeIf { it >= 0 } ?: -1L
    }

    /**
     * MLST 항목 줄을 해석한다.
     * @param entryLine 앞 공백을 뗀 항목 줄
     * @return 해석한 항목. commons-net 해석기가 해석하지 못하면 null
     */
    private fun parseMlstEntry(entryLine: String): FTPFile? = try {
        MLSxEntryParser.parseEntry(entryLine)
    } catch (e: NumberFormatException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    /**
     * 목록에 보이지 않는 항목이 남아 거부됐을 수 있는 명령인지 판별한다. 서버 응답만으로는 원인을 알 수 없어 가능성으로 알린다.
     * RMD는 목록에서 본 하위 항목을 모두 지운 뒤에만 보내지만, 목록은 서버가 드러내는 항목뿐이라(RFC 3659 §7.1, LIST의 유닉스 계열 `.` 항목 등)
     * 서버가 숨긴 항목이 남아 거부됐을 수 있다. 클라이언트는 그런 항목을 알아낼 방법이 없고, 거부 응답은 권한 없음과 비어 있지 않음을 구분하지 않으므로 가능성으로 알린다.
     * @param command 거부된 명령
     * @return 숨은 항목이 남아 거부됐을 수 있으면 true
     */
    private fun mayHaveHiddenEntries(command: FtpCommand): Boolean = when (command) {
        FtpCommand.RMD -> true
        FtpCommand.CWD, FtpCommand.RENAME, FtpCommand.DELE, FtpCommand.MKD -> false
    }
}
