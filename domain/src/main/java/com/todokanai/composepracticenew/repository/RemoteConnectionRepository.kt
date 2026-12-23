package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteConnectionState
import kotlinx.coroutines.flow.StateFlow

interface RemoteConnectionRepository {

    /** 연결 또는 연결 해제가 진행 중이면 true를 방출한다. */
    val isConnecting: StateFlow<Boolean>

    val connectionState: StateFlow<RemoteConnectionState>
}
