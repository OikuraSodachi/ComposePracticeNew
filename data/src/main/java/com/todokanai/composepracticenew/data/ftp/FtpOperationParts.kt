package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import kotlinx.coroutines.CoroutineDispatcher

internal class FtpOperationParts<S>(
    private val session: S,
    private val ioDispatcher: CoroutineDispatcher,
    treeMemoryLimitBytes: Long = FtpTreeCollector.TREE_MEMORY_LIMIT_BYTES
) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session), ioDispatcher)

    private val runner = FtpCommandRunner(session, ioDispatcher)

    val trees = FtpTreeCollector(listing, treeMemoryLimitBytes)

    val deletion = FtpRemoteDeletion(trees, runner)

    fun downloader(leftovers: LeftoverDiscarder, throttle: TransferThrottle): FtpDownloader =
        FtpDownloader(session, trees, DataCommandRunner(session), leftovers, throttle, ioDispatcher)

    fun uploader(notices: OperationNoticeReporter, throttle: TransferThrottle): FtpUploader =
        FtpUploader(session, DataCommandRunner(session), notices, throttle, ioDispatcher)
}
