package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.StoredTransferLimits
import kotlinx.coroutines.flow.Flow

interface TransferLimitReader {
    /** 저장된 설정을 읽지 못하면, 다시 읽을 때까지 [StoredTransferLimits.Unreadable]을 내보낸다. */
    val limits: Flow<StoredTransferLimits>
}
