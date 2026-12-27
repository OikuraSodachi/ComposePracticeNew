package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit

data class TransferLimitUiState(val limits: TransferLimits?) {
    val isUnreadable: Boolean get() = limits == null
}

private const val KB = 1024L
private const val MB = 1024L * KB

val transferRateLimitOptions: List<TransferRateLimit> = listOf(TransferRateLimit.Unlimited) +
    listOf(256 * KB, 512 * KB, 1 * MB, 2 * MB, 5 * MB, 10 * MB).map(TransferRateLimit::BytesPerSecond)
