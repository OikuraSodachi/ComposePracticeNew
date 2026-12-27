package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

internal class FtpOperationParts<S>(private val session: S, treeMemoryLimitBytes: Long = FtpTreeCollector.TREE_MEMORY_LIMIT_BYTES) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session))

    private val runner = FtpCommandRunner(session)

    val trees = FtpTreeCollector(listing, treeMemoryLimitBytes)

    val deletion = FtpRemoteDeletion(trees, runner)

    fun downloader(leftovers: LeftoverDiscarder, throttle: TransferThrottle): FtpDownloader =
        FtpDownloader(session, trees, DataCommandRunner(session), leftovers, throttle)

    fun uploader(notices: OperationNoticeReporter, throttle: TransferThrottle): FtpUploader =
        FtpUploader(session, DataCommandRunner(session), notices, throttle)
}
