package com.todokanai.composepracticenew.data.room

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.model.RemoteStorageReset
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageResetNotices @Inject constructor(
    private val record: CorruptDatabaseRecord,
    @ApplicationScope private val appScope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : RemoteStorageResetRepository {

    private val box = NoticeBox<RemoteStorageReset>()
    private val lock = Any()

    @Volatile
    private var recordChecked = false

    override val pending: StateFlow<List<PendingNotice<RemoteStorageReset>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    fun moveAway(corruptDatabase: File) = synchronized(lock) {
        record.moveHere(corruptDatabase)
        recordChecked = false
    }

    suspend fun onDatabaseAccessSucceeded() {
        if (!recordChecked) withContext(ioDispatcher) { reportRecordedReset() }
    }

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) {
        box.complete(id)
        appScope.launch(ioDispatcher) { eraseShownRecord() }
    }

    override fun release(id: Long) = box.release(id)

    private fun reportRecordedReset() = synchronized(lock) {
        if (recordChecked) return
        if (record.exists()) box.report(RemoteStorageReset)
        recordChecked = true
    }

    private fun eraseShownRecord() = synchronized(lock) {
        if (recordChecked && box.isEmpty()) record.erase()
    }
}
