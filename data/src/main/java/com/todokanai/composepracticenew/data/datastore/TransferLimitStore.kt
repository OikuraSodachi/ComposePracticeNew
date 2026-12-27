package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import com.todokanai.composepracticenew.model.StoredTransferLimits
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.repository.TransferLimitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransferLimitStore @Inject constructor(
    private val store: PreferencesStore
) : TransferLimitRepository {

    override val limits: Flow<StoredTransferLimits> = store.dataOrNull
        .map { if (it == null) StoredTransferLimits.Unreadable else StoredTransferLimits.Loaded(it.toTransferLimits()) }
        .distinctUntilChanged()

    override fun save(direction: TransferDirection, limit: TransferRateLimit) = store.launchEdit {
        when (limit) {
            TransferRateLimit.Unlimited -> it.remove(keyOf(direction))
            is TransferRateLimit.BytesPerSecond -> it[keyOf(direction)] = limit.value
        }
    }

    private fun Preferences.toTransferLimits() = TransferLimits(
        upload = limitOf(TransferDirection.UPLOAD),
        download = limitOf(TransferDirection.DOWNLOAD),
    )

    private fun Preferences.limitOf(direction: TransferDirection): TransferRateLimit =
        this[keyOf(direction)]?.let(TransferRateLimit::BytesPerSecond) ?: TransferRateLimit.Unlimited

    private fun keyOf(direction: TransferDirection) = when (direction) {
        TransferDirection.UPLOAD -> UPLOAD_LIMIT
        TransferDirection.DOWNLOAD -> DOWNLOAD_LIMIT
    }

    private companion object {
        val UPLOAD_LIMIT = longPreferencesKey("transfer_limit_upload_bytes_per_second")
        val DOWNLOAD_LIMIT = longPreferencesKey("transfer_limit_download_bytes_per_second")
    }
}
