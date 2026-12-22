package com.todokanai.composepracticenew.data.room

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.model.RemoteStorageReset
import com.todokanai.composepracticenew.repository.NoticeBox
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageResetNotices @Inject constructor() : RemoteStorageResetRepository {

    private val box = NoticeBox<RemoteStorageReset>()
    private val resetting = AtomicBoolean(false)

    override val pending: StateFlow<List<PendingNotice<RemoteStorageReset>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    fun onDatabaseDeleted() = resetting.set(true)

    fun onDatabaseAccessSucceeded() {
        if (resetting.compareAndSet(true, false)) box.report(RemoteStorageReset)
    }

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
