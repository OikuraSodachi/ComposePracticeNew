package com.todokanai.composepracticenew.model

sealed interface StoredTransferLimits {
    data class Loaded(val limits: TransferLimits) : StoredTransferLimits

    data object Unreadable : StoredTransferLimits
}
