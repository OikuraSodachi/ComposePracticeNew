package com.todokanai.composepracticenew.repository

import androidx.room.Room
import com.todokanai.composepracticenew.data.room.MyDatabase
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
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
        .allowMainThreadQueries()
        .setQueryExecutor(Runnable::run)
        .setTransactionExecutor(Runnable::run)
        .build()
    private val repository = RemoteStorageRepositoryImpl(database.remoteStorageInfoDao())
    private val item = RemoteStorageItem(id = 1, name = "nas", address = "a", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8"))

    @After
    fun close() {
        database.close()
    }

    @Test
    fun `같은 id로 저장하면 그 서버를 교체한다`() = runTest {
        repository.insert(item)
        repository.insert(item.copy(name = "office"))

        assertEquals(RemoteStorageListing.Loaded(listOf(item.copy(name = "office"))), repository.getAll().first())
    }
}
