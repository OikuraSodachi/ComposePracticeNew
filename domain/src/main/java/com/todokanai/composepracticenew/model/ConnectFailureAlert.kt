package com.todokanai.composepracticenew.model

/** 접속 정보·네트워크를 확인하고 다시 시도할 원격 연결 실패만 담는다. */
sealed interface ConnectFailureAlert {
    data object ConnectionFailed : ConnectFailureAlert

    data object TimedOut : ConnectFailureAlert

    data object HostNotFound : ConnectFailureAlert

    data object Unreachable : ConnectFailureAlert

    data class ServiceUnavailable(val reply: String) : ConnectFailureAlert

    data class LoginRefused(val reply: String) : ConnectFailureAlert
}
