package com.todokanai.composepracticenew.model

/** 저장된 원격 서버를 [action]하지 못해 목록이 바뀌지 않았다는 알림. */
data class RemoteStorageWriteFailureAlert(val action: RemoteStorageWriteAction, val reason: RemoteStorageStoreFailure)

enum class RemoteStorageWriteAction {
    SAVE,
    DELETE,
}
