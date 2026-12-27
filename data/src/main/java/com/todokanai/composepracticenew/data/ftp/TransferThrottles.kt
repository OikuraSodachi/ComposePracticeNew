package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class TransferThrottles(val upload: TransferThrottle, val download: TransferThrottle) {

    private constructor(limits: Flow<TransferLimits>) : this(
        upload = throttleOf(limits, TransferDirection.UPLOAD),
        download = throttleOf(limits, TransferDirection.DOWNLOAD)
    )

    @Inject constructor(repo: TransferLimitRepository, @ApplicationScope scope: CoroutineScope) : this(lastReadLimitsOf(repo, scope))

    private companion object {
        fun throttleOf(limits: Flow<TransferLimits>, direction: TransferDirection) =
            TransferThrottle { limits.first().limitOf(direction) }

        fun lastReadLimitsOf(repo: TransferLimitRepository, scope: CoroutineScope): Flow<TransferLimits> =
            repo.limits
                .runningFold(null, ::limitsAfter)
                .stateIn(scope, SharingStarted.Eagerly, null)
                .filterNotNull()

        fun limitsAfter(last: TransferLimits?, stored: StoredTransferLimits): TransferLimits? = when (stored) {
            is StoredTransferLimits.Loaded -> stored.limits
            StoredTransferLimits.Unreadable -> last ?: TransferLimits()
        }
    }
}
