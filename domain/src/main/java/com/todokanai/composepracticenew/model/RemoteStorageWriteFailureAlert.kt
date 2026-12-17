package com.todokanai.composepracticenew.model

data class RemoteStorageWriteFailureAlert(val action: RemoteStorageWriteAction, val reason: RemoteStorageStoreFailure)

enum class RemoteStorageWriteAction {
    SAVE,
    DELETE,
}
