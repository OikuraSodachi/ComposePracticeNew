package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferRateLimit
import kotlinx.coroutines.flow.Flow

interface TransferLimitRepository {
    /** 저장된 설정을 읽지 못하면, 다시 읽을 때까지 [StoredTransferLimits.Unreadable]을 내보낸다. */
    val limits: Flow<StoredTransferLimits>

    /** 상한은 같은 방향으로 진행 중인 원격 전송의 합계에 걸리며, 진행 중인 전송에도 적용된다. */
    fun save(direction: TransferDirection, limit: TransferRateLimit)
}
