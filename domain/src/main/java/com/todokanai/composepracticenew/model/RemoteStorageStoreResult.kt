package com.todokanai.composepracticenew.model

/** 저장된 원격 서버를 추가·교체·삭제한 결과. 실패하면 저장된 목록은 바뀌지 않는다. */
sealed interface RemoteStorageWriteResult {

    data object Written : RemoteStorageWriteResult

    data class Failed(val reason: RemoteStorageStoreFailure, val cause: Throwable) : RemoteStorageWriteResult
}

/** 저장된 원격 서버 목록을 읽은 결과. */
sealed interface RemoteStorageListing {

    data class Loaded(val items: List<RemoteStorageItem>) : RemoteStorageListing

    /** 목록을 읽지 못했다. 저장소가 다시 읽기를 이어 가며, 회복하면 [Loaded]가 뒤따른다. */
    data class Failed(val reason: RemoteStorageStoreFailure, val cause: Throwable) : RemoteStorageListing
}

/** 저장된 원격 서버 목록에 접근하지 못한 이유. 기기 상태 때문이라 공간을 확보하거나 다시 시도하면 될 수 있다. */
enum class RemoteStorageStoreFailure {
    STORAGE_FULL,
    DISK_IO,
}
