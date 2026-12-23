package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.OperationNotice
import com.todokanai.composepracticenew.repository.OperationNoticeRepository

class OperationNoticeUseCase(private val repo: OperationNoticeRepository) : NoticeDelivery<OperationNotice> {
    override suspend fun deliver(show: suspend (OperationNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
