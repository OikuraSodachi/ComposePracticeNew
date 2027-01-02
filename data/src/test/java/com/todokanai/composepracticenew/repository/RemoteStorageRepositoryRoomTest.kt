package com.todokanai.composepracticenew.repository

import androidx.room.Room
import com.todokanai.composepracticenew.data.room.DatabaseCorruption
import com.todokanai.composepracticenew.data.room.GuardedOpenHelperFactory
import com.todokanai.composepracticenew.data.room.MyDatabase
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteStorageRepositoryRoomTest {

    private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MyDatabase::class.java)
        .openHelperFactory(GuardedOpenHelperFactory(DatabaseCorruption()))
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()
    private val repository = RemoteStorageRepositoryImpl(database.remoteStorageInfoDao())
    private val item = RemoteStorageItem(id = 1, server = RemoteServer(name = "nas", address = "a", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")))

    @After
    fun close() {
        database.close()
    }

    @Test
    fun `같은 서버를 두 번 추가하면 서로 다른 id로 둘이 남는다`() = runTest {
        repository.add(item.server)
        repository.add(item.server)

        val stored = storedItems()
        assertEquals(listOf(item.server, item.server), stored.map { it.server })
        assertEquals(2, stored.map { it.id }.distinct().size)
    }

    @Test
    fun `교체하면 그 id의 서버만 바뀐다`() = runTest {
        repository.add(item.server)
        repository.add(item.server)
        val (edited, other) = storedItems()
        val office = item.server.copy(name = "office")

        repository.replace(edited.id, office)

        assertEquals(setOf(edited.copy(server = office), other), storedItems().toSet())
    }

    @Test
    fun `이미 지워진 서버를 교체하면 같은 id로 다시 저장한다`() = runTest {
        repository.add(item.server)
        val stored = storedItems().single()
        repository.delete(stored)

        repository.replace(stored.id, stored.server)

        assertEquals(listOf(stored), storedItems())
    }

    @Test
    fun `저장 공간이 부족하면 실패를 돌려주고 저장된 목록은 바뀌지 않는다`() = runTest {
        repository.replace(item.id, item.server)
        allowNoMorePages()

        val result = repository.add(item.server.copy(name = "x".repeat(1_000_000)))

        assertEquals(RemoteStorageStoreFailure.STORAGE_FULL, (result as RemoteStorageWriteResult.Failed).reason)
        assertEquals(RemoteStorageListing.Loaded(listOf(item)), repository.getAll().first())
    }

    private suspend fun storedItems(): List<RemoteStorageItem> = (repository.getAll().first() as RemoteStorageListing.Loaded).items

    private fun allowNoMorePages() {
        val sqlite = database.openHelper.writableDatabase
        val pages = sqlite.query("PRAGMA page_count").use { it.moveToFirst(); it.getInt(0) }
        sqlite.query("PRAGMA max_page_count = $pages").use { it.moveToFirst() }
    }
}
