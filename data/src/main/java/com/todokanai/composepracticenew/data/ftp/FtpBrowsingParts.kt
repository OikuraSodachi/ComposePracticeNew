package com.todokanai.composepracticenew.data.ftp

import kotlinx.coroutines.CoroutineDispatcher


internal class FtpBrowsingParts<S>(session: S, ioDispatcher: CoroutineDispatcher) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session), ioDispatcher)

    val executor = FtpCommandExecutor(FtpCommandRunner(session, ioDispatcher))
}
