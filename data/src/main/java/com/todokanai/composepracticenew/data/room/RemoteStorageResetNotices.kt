package com.todokanai.composepracticenew.data.room

import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.RemoteStorageReset
import com.todokanai.composepracticenew.repository.NoticeInbox
import com.todokanai.composepracticenew.repository.RemoteStorageResetRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteStorageResetNotices private constructor(
    private val box: NoticeBox<RemoteStorageReset>,
    private val record: CorruptDatabaseRecord,
    private val appScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher
) : RemoteStorageResetRepository, NoticeInbox<RemoteStorageReset> by box {

    @Inject constructor(
        record: CorruptDatabaseRecord,
        @ApplicationScope appScope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(NoticeBox(), record, appScope, ioDispatcher)

    private val lock = Any()

    @Volatile
    private var recordChecked = false

    fun moveAway(corruptDatabase: File) = synchronized(lock) {
        record.moveHere(corruptDatabase)
        recordChecked = false
    }

    suspend fun onDatabaseAccessSucceeded() {
        if (!recordChecked) withContext(ioDispatcher) { reportRecordedReset() }
    }

    override fun complete(id: Long) {
        box.complete(id)
        appScope.launch(ioDispatcher) { eraseShownRecord() }
    }

    private fun reportRecordedReset() = synchronized(lock) {
        if (recordChecked) return
        if (record.exists()) box.report(RemoteStorageReset)
        recordChecked = true
    }

    private fun eraseShownRecord() = synchronized(lock) {
        if (recordChecked && box.isEmpty()) record.erase()
    }
}
