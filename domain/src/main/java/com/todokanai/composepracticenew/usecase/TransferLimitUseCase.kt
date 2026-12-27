package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import kotlinx.coroutines.flow.Flow

class TransferLimitUseCase(private val repo: TransferLimitRepository) {
    val limits: Flow<StoredTransferLimits> = repo.limits

    fun save(direction: TransferDirection, limit: TransferRateLimit) = repo.save(direction, limit)
}
