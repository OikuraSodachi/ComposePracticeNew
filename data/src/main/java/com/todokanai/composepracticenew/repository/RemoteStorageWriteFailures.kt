package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageWriteFailures private constructor(private val box: NoticeBox<RemoteStorageWriteFailureAlert>) :
    RemoteStorageWriteFailureRepository, RemoteStorageWriteFailureReporter, NoticeInbox<RemoteStorageWriteFailureAlert> by box {

    @Inject constructor() : this(NoticeBox())

    override fun report(alert: RemoteStorageWriteFailureAlert) = box.report(alert)
}
