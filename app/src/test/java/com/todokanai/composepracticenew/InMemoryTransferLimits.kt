package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import kotlinx.coroutines.flow.MutableStateFlow

internal class InMemoryTransferLimits : TransferLimitRepository {
    private var saved = TransferLimits()

    override val limits = MutableStateFlow<StoredTransferLimits>(StoredTransferLimits.Loaded(saved))

    override fun save(direction: TransferDirection, limit: TransferRateLimit) {
        saved = when (direction) {
            TransferDirection.UPLOAD -> saved.copy(upload = limit)
            TransferDirection.DOWNLOAD -> saved.copy(download = limit)
        }
        limits.value = StoredTransferLimits.Loaded(saved)
    }

    fun failToRead() {
        limits.value = StoredTransferLimits.Unreadable
    }
}
