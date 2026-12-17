package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageWriteFailures @Inject constructor() : RemoteStorageWriteFailureRepository, RemoteStorageWriteFailureReporter {

    /** 실패는 사용자가 저장·삭제할 때마다 하나라 사용자 동작 수를 넘지 않는다. */
    private val box = NoticeBox<RemoteStorageWriteFailureAlert>()

    override val pending: StateFlow<List<PendingNotice<RemoteStorageWriteFailureAlert>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    override fun report(alert: RemoteStorageWriteFailureAlert) = box.report(alert)

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
