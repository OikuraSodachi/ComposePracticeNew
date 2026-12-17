package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert

interface RemoteStorageWriteFailureReporter {
    /** 저장된 원격 서버를 바꾸지 못했음을 맡긴다. 호출 스레드에서 바로 반환한다. */
    fun report(alert: RemoteStorageWriteFailureAlert)
}
