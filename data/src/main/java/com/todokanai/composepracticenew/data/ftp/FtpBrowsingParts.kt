package com.todokanai.composepracticenew.data.ftp

internal class FtpBrowsingParts<S>(session: S) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session))

    val executor = FtpCommandExecutor(session, FtpCommandRunner(session))
}
