package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.model.PendingNotice
import kotlinx.coroutines.flow.StateFlow

interface ConnectionLossNoticeRepository : NoticeInbox<ConnectionLossNotice> {
    /** 새 연결을 시작하면 남은 끊김을 버린다. */
    override val pending: StateFlow<List<PendingNotice<ConnectionLossNotice>>>
}
