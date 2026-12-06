package com.todokanai.composepracticenew.model

/** 화면에 잠깐 알릴 원격 연결 실패. 접속 정보·네트워크를 확인하고 다시 시도할 실패만 해당한다. */
enum class ConnectFailureAlert {
    /** 아래로 나눌 수 없는 연결 실패. */
    CONNECTION_FAILED,

    TIMED_OUT,

    HOST_NOT_FOUND,

    UNREACHABLE,

    LOGIN_REFUSED,
}
