package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.LeftoverDiscarder
import com.todokanai.composepracticenew.repository.OperationNoticeReporter

/**
 * 작업 세션 하나 위에 진행 표시가 있는 원격 작업(삭제·전송)의 FTP 명령 부품을 조립한다. 부품은 모두 이 세션에만 명령을 보낸다.
 * 탐색 세션은 [FtpBrowsingParts]만 받으므로 삭제·전송 부품을 쓸 수 없다(#441, 세션 단위는 [FtpSessionManager]).
 * 세션은 접속 한 번만 살므로([FtpSession]), 세션마다 새로 조립한다.
 * @param treeMemoryLimitBytes 트리 수집의 메모리 상한(바이트). null이면 앱의 기본 상한
 */
internal class FtpOperationParts<S>(private val session: S, treeMemoryLimitBytes: Long? = null) where S : FtpCommandSession, S : FtpDataCommandSession {

    val listing = FtpListingReader(session, DataCommandRunner(session))

    private val runner = FtpCommandRunner(session)

    val executor = FtpCommandExecutor(session, runner)

    val trees = treeMemoryLimitBytes?.let { FtpTreeCollector(listing, it) } ?: FtpTreeCollector(listing)

    val deletion = FtpRemoteDeletion(trees, runner)

    fun downloader(leftovers: LeftoverDiscarder): FtpDownloader =
        FtpDownloader(session, trees, DataCommandRunner(session), leftovers)

    fun uploader(notices: OperationNoticeReporter): FtpUploader =
        FtpUploader(session, executor, DataCommandRunner(session), notices)
}
