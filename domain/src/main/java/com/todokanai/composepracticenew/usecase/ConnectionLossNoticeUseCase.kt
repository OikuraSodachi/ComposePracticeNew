package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository

class ConnectionLossNoticeUseCase(private val repo: ConnectionLossNoticeRepository) : NoticeDelivery<ConnectionLossNotice> {
    override suspend fun deliver(show: suspend (ConnectionLossNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
