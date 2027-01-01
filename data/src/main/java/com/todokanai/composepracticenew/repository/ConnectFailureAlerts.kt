package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.model.PendingNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectFailureAlerts @Inject constructor() :
    ConnectFailureAlertRepository, ConnectFailureAlertReporter, ConnectAttemptListener {

    private val box = NoticeBox<ConnectFailureAlert>()

    override val pending: StateFlow<List<PendingNotice<ConnectFailureAlert>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    override fun report(alert: ConnectFailureAlert) = box.report(alert)

    override fun connectionStarted() = box.discard { true }

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
