package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageWriteFailures @Inject constructor() : RemoteStorageWriteFailureRepository, RemoteStorageWriteFailureReporter {

    private val box = NoticeBox<RemoteStorageWriteFailureAlert>()

    override val pending: StateFlow<List<PendingNotice<RemoteStorageWriteFailureAlert>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    override fun report(alert: RemoteStorageWriteFailureAlert) = box.report(alert)

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
