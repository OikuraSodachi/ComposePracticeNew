package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.ConnectionLossNoticeReporter
import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.ConnectionLossNotice
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionLossNotices private constructor(private val box: NoticeBox<ConnectionLossNotice>) :
    ConnectionLossNoticeRepository, ConnectionLossNoticeReporter, NoticeInbox<ConnectionLossNotice> by box {

    @Inject constructor() : this(NoticeBox())

    override fun connectedSessionLost() = box.report(ConnectionLossNotice)

    override fun connectionStarted() = box.discard { true }
}
