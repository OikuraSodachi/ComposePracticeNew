package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageItem as DomainRemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureReporter
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.ui.model.RemoteStorageInput
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import com.todokanai.composepracticenew.usecase.RemoteStorageWriteFailureReportUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteStorageEditorTest {

    private val storages = RecordingRemoteStorages()
    private val reported = mutableListOf<RemoteStorageWriteFailureAlert>()
    private val cause = RuntimeException()
    private var isOpeningTaskRunning = false

    private val editor = RemoteStorageEditor(
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        remoteStorageUseCase = RemoteStorageUseCase(storages),
        writeFailureReportUseCase = RemoteStorageWriteFailureReportUseCase(object : RemoteStorageWriteFailureReporter {
            override fun report(alert: RemoteStorageWriteFailureAlert) {
                reported += alert
            }
        }),
        isOpeningTaskRunning = { isOpeningTaskRunning },
    )

    @Test
    fun `저장에 실패하면 저장 실패를 알림함에 맡긴다`() {
        storages.writeResult = RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.STORAGE_FULL, cause)

        editor.save(input(editedId = null))

        assertEquals(listOf(RemoteStorageWriteFailureAlert(RemoteStorageWriteAction.SAVE, RemoteStorageStoreFailure.STORAGE_FULL)), reported)
    }

    @Test
    fun `수정 저장에 실패하면 저장 실패를 알림함에 맡긴다`() {
        storages.writeResult = RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.DISK_IO, cause)

        editor.save(input(editedId = item.id))

        assertEquals(listOf(item.id), storages.replaced)
        assertEquals(emptyList<String>(), storages.added)
        assertEquals(listOf(RemoteStorageWriteFailureAlert(RemoteStorageWriteAction.SAVE, RemoteStorageStoreFailure.DISK_IO)), reported)
    }

    @Test
    fun `삭제에 실패하면 삭제 실패를 알림함에 맡긴다`() {
        storages.writeResult = RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.DISK_IO, cause)

        editor.delete(item)

        assertEquals(listOf(RemoteStorageWriteFailureAlert(RemoteStorageWriteAction.DELETE, RemoteStorageStoreFailure.DISK_IO)), reported)
    }

    @Test
    fun `저장에 성공하면 알리지 않는다`() {
        editor.save(input(editedId = null))

        assertEquals(listOf("server"), storages.added)
        assertEquals(emptyList<RemoteStorageWriteFailureAlert>(), reported)
    }

    @Test
    fun `저장소를 여는 동안 수정과 삭제는 무시하고 추가는 저장한다`() {
        isOpeningTaskRunning = true

        editor.save(input(editedId = item.id))
        editor.delete(item)
        assertEquals(emptyList<Long>(), storages.replaced)
        assertEquals(emptyList<Long>(), storages.deleted)

        editor.save(input(editedId = null))
        assertEquals(listOf("server"), storages.added)
    }

    private val item = RemoteStorageItem(
        id = 1, name = "server", address = "host", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")
    )

    private fun input(editedId: Long?) = RemoteStorageInput(
        editedId = editedId, name = "server", address = "host", port = "21", userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")
    )

    private class RecordingRemoteStorages : RemoteStorageRepository {
        val added = mutableListOf<String>()
        val replaced = mutableListOf<Long>()
        val deleted = mutableListOf<Long>()
        var writeResult: RemoteStorageWriteResult = RemoteStorageWriteResult.Written

        override fun getAll() = emptyFlow<RemoteStorageListing>()

        override suspend fun add(server: RemoteServer): RemoteStorageWriteResult {
            added += server.name
            return writeResult
        }

        override suspend fun replace(id: Long, server: RemoteServer): RemoteStorageWriteResult {
            replaced += id
            return writeResult
        }

        override suspend fun delete(item: DomainRemoteStorageItem): RemoteStorageWriteResult {
            deleted += item.id
            return writeResult
        }
    }
}
