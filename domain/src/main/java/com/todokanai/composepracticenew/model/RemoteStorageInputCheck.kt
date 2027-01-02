package com.todokanai.composepracticenew.model

sealed interface RemoteStorageInputCheck {

    class Valid internal constructor(internal val editedId: Long?, internal val server: RemoteServer) : RemoteStorageInputCheck

    data class Invalid(val errors: Set<RemoteStorageInputError>) : RemoteStorageInputCheck {
        init {
            require(errors.isNotEmpty()) { "위반한 규칙이 없는 입력은 Invalid가 아니다" }
        }
    }
}
