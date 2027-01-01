package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.ConnectionLossNoticeReporter
import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.model.PendingNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionLossNotices @Inject constructor() : ConnectionLossNoticeRepository, ConnectionLossNoticeReporter {

    private val box = NoticeBox<ConnectionLossNotice>()

    override val pending: StateFlow<List<PendingNotice<ConnectionLossNotice>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    override fun connectedSessionLost() = box.report(ConnectionLossNotice)

    override fun connectionStarted() = box.discard { true }

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
