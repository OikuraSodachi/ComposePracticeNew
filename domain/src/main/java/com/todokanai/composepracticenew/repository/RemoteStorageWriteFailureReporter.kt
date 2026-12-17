package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert

interface RemoteStorageWriteFailureReporter {
    /** 호출 스레드에서 바로 반환한다. */
    fun report(alert: RemoteStorageWriteFailureAlert)
}
