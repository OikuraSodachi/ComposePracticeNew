package com.todokanai.composepracticenew.ui.model

import androidx.annotation.StringRes
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert

fun remoteStorageWriteFailureTextOf(alert: RemoteStorageWriteFailureAlert): UiText =
    UiText.Resource(writeActionMessage(alert.action), listOf(storeFailureTextOf(alert.reason)))

fun remoteStorageListFailureTextOf(reason: RemoteStorageStoreFailure): UiText =
    UiText.Resource(R.string.remote_storage_list_failed, listOf(storeFailureTextOf(reason)))

@StringRes
private fun writeActionMessage(action: RemoteStorageWriteAction): Int = when (action) {
    RemoteStorageWriteAction.SAVE -> R.string.toast_remote_storage_save_failed
    RemoteStorageWriteAction.DELETE -> R.string.toast_remote_storage_delete_failed
}

private fun storeFailureTextOf(reason: RemoteStorageStoreFailure): UiText = when (reason) {
    RemoteStorageStoreFailure.STORAGE_FULL -> UiText.Resource(R.string.remote_storage_store_full)
    RemoteStorageStoreFailure.DISK_IO -> UiText.Resource(R.string.remote_storage_store_disk_io)
}
