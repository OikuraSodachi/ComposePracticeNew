package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationNotice
import com.todokanai.composepracticenew.model.PendingNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OperationNotices @Inject constructor() : OperationNoticeRepository, OperationNoticeReporter {

    private val box = NoticeBox<OperationNotice>()

    override val pending: StateFlow<List<PendingNotice<OperationNotice>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    override fun report(message: NoticeMessage) = box.report(OperationNotice(message))

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
