package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

/** 탐색 세션은 [FtpBrowsingParts]만 받으므로 삭제·전송 부품을 쓸 수 없다(#441). 세션은 접속 한 번만 살므로([FtpSession]) 세션마다 새로 조립한다. */
internal class FtpOperationParts<S>(private val session: S, treeMemoryLimitBytes: Long = FtpTreeCollector.TREE_MEMORY_LIMIT_BYTES) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session))

    private val runner = FtpCommandRunner(session)

    val executor = FtpCommandExecutor(session, runner)

    val trees = FtpTreeCollector(listing, treeMemoryLimitBytes)

    val deletion = FtpRemoteDeletion(trees, runner)

    fun downloader(leftovers: LeftoverDiscarder): FtpDownloader =
        FtpDownloader(session, trees, DataCommandRunner(session), leftovers)

    fun uploader(notices: OperationNoticeReporter): FtpUploader =
        FtpUploader(session, executor, DataCommandRunner(session), notices)
}
