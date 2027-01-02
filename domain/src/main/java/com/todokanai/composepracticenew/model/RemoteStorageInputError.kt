package com.todokanai.composepracticenew.model

enum class RemoteStorageInputError {
    NAME_BLANK,

    ADDRESS_BLANK,

    /** 포트가 정수가 아니거나 [RemoteStorageItem.PORT_RANGE]를 벗어났다. */
    PORT_OUT_OF_RANGE
}
