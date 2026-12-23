package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.repository.ConnectFailureAlertRepository

class ConnectFailureAlertUseCase(private val repo: ConnectFailureAlertRepository) : NoticeDelivery<ConnectFailureAlert> {
    override suspend fun deliver(show: suspend (ConnectFailureAlert) -> Unit): Nothing = repo.deliverOneByOne(show)
}
