package com.todokanai.composepracticenew.model

/** 실패하면 저장된 목록은 바뀌지 않는다. */
sealed interface RemoteStorageWriteResult {

    data object Written : RemoteStorageWriteResult

    data class Failed(val reason: RemoteStorageStoreFailure, val cause: Throwable) : RemoteStorageWriteResult
}

sealed interface RemoteStorageListing {

    data class Loaded(val items: List<RemoteStorageItem>) : RemoteStorageListing

    /** 목록을 읽지 못했다. 저장소가 다시 읽기를 이어 가며, 회복하면 [Loaded]가 뒤따른다. */
    data class Failed(val reason: RemoteStorageStoreFailure, val cause: Throwable) : RemoteStorageListing
}

enum class RemoteStorageStoreFailure {
    STORAGE_FULL,
    DISK_IO,
}
