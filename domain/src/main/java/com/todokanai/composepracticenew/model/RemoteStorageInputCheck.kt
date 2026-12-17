package com.todokanai.composepracticenew.model

sealed interface RemoteStorageInputCheck {

    class Valid internal constructor(internal val item: RemoteStorageItem) : RemoteStorageInputCheck

    /** [errors]는 비어 있지 않아야 한다. */
    data class Invalid(val errors: Set<RemoteStorageInputError>) : RemoteStorageInputCheck {
        init {
            require(errors.isNotEmpty()) { "위반한 규칙이 없는 입력은 Invalid가 아니다" }
        }
    }
}
