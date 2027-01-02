package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.ConnectFailureAlert
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectFailureAlerts private constructor(private val box: NoticeBox<ConnectFailureAlert>) :
    ConnectFailureAlertRepository, ConnectFailureAlertReporter, ConnectAttemptListener, NoticeInbox<ConnectFailureAlert> by box {

    @Inject constructor() : this(NoticeBox())

    override fun report(alert: ConnectFailureAlert) = box.report(alert)

    override fun connectionStarted() = box.discard { true }
}
