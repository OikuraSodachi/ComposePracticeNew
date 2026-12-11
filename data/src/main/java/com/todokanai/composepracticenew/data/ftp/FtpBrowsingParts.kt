package com.todokanai.composepracticenew.data.ftp

/**
 * 삭제·전송 부품은 담지 않는다 — 진행 표시가 있는 작업은 작업 세션([FtpOperationParts])에서만 실행되도록(#441, 세션 단위는 [FtpSessionManager]). 세션은 접속 한 번만 살므로([FtpSession]), 세션마다 새로 조립한다.
 */
internal class FtpBrowsingParts<S>(session: S) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session))

    val executor = FtpCommandExecutor(session, FtpCommandRunner(session))
}
