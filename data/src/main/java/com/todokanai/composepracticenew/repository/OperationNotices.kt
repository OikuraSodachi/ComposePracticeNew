package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationNotice
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OperationNotices private constructor(private val box: NoticeBox<OperationNotice>) :
    OperationNoticeRepository, OperationNoticeReporter, NoticeInbox<OperationNotice> by box {

    @Inject constructor() : this(NoticeBox())

    override fun report(message: NoticeMessage) = box.report(OperationNotice(message))
}
