package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureRepository

class RemoteStorageWriteFailureAlertUseCase(private val repo: RemoteStorageWriteFailureRepository) : NoticeDelivery<RemoteStorageWriteFailureAlert> {
    override suspend fun deliver(show: suspend (RemoteStorageWriteFailureAlert) -> Unit): Nothing = repo.deliverOneByOne(show)
}
