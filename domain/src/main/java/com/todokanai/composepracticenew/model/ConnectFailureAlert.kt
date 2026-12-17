package com.todokanai.composepracticenew.model

/** 다시 시도하면 될 수 있는 원격 연결 실패. 접속 정보·네트워크를 확인하고 다시 시도할 실패만 담는다. */
enum class ConnectFailureAlert {
    CONNECTION_FAILED,

    TIMED_OUT,

    HOST_NOT_FOUND,

    UNREACHABLE,

    LOGIN_REFUSED,
}
