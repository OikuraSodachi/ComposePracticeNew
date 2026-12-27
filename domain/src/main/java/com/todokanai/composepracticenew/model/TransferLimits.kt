package com.todokanai.composepracticenew.model

enum class TransferDirection { UPLOAD, DOWNLOAD }

sealed interface TransferRateLimit {
    data object Unlimited : TransferRateLimit

    data class BytesPerSecond(val value: Long) : TransferRateLimit {
        init {
            require(value > 0) { "value must be positive: $value" }
        }
    }
}

data class TransferLimits(
    val upload: TransferRateLimit = TransferRateLimit.Unlimited,
    val download: TransferRateLimit = TransferRateLimit.Unlimited,
) {
    fun limitOf(direction: TransferDirection): TransferRateLimit = when (direction) {
        TransferDirection.UPLOAD -> upload
        TransferDirection.DOWNLOAD -> download
    }
}
