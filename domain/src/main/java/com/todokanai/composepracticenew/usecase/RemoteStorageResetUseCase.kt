package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteStorageReset
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository

class RemoteStorageResetUseCase(private val repo: RemoteStorageResetRepository) : NoticeDelivery<RemoteStorageReset> {
    override suspend fun deliver(show: suspend (RemoteStorageReset) -> Unit): Nothing = repo.deliverOneByOne(show)
}
