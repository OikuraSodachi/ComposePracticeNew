package com.todokanai.composepracticenew.repository

import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteFullException
import com.todokanai.composepracticenew.data.room.RemoteStorageInfo
import com.todokanai.composepracticenew.data.room.RemoteStorageInfoDao
import com.todokanai.composepracticenew.data.room.StoredProtocol
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RemoteStorageRepositoryImplTest {

    private val item = RemoteStorageItem(id = 1, server = RemoteServer(name = "nas", address = "a", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")))

    @Test
    fun `저장 공간이 부족하면 저장 실패를 결과로 돌려준다`() = runTest {
        val error = SQLiteFullException()
        val repository = RemoteStorageRepositoryImpl(FakeDao(writeError = error))

        assertEquals(RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.STORAGE_FULL, error), repository.add(item.server))
    }

    @Test
    fun `디스크 입출력 오류면 삭제 실패를 결과로 돌려준다`() = runTest {
        val error = SQLiteDiskIOException()
        val repository = RemoteStorageRepositoryImpl(FakeDao(writeError = error))

        assertEquals(RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.DISK_IO, error), repository.delete(item))
    }

    @Test
    fun `DB 파일을 열지 못하면 저장 실패를 결과로 돌려준다`() = runTest {
        val error = SQLiteCantOpenDatabaseException()
        val repository = RemoteStorageRepositoryImpl(FakeDao(writeError = error))

        assertEquals(RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.DISK_IO, error), repository.add(item.server))
    }

    @Test
    fun `초기화한 뒤에도 남은 손상은 저장 장치의 실패로 돌려준다`() = runTest {
        val error = SQLiteDatabaseCorruptException()
        val repository = RemoteStorageRepositoryImpl(FakeDao(writeError = error))

        assertEquals(RemoteStorageWriteResult.Failed(RemoteStorageStoreFailure.DISK_IO, error), repository.add(item.server))
    }

    @Test
    fun `기기 상태가 아닌 SQLite 예외는 결과로 바꾸지 않고 던진다`() = runTest {
        val repository = RemoteStorageRepositoryImpl(FakeDao(writeError = SQLiteConstraintException()))

        assertTrue(runCatching { repository.add(item.server) }.exceptionOrNull() is SQLiteConstraintException)
    }

    @Test
    fun `읽기에 실패할 때마다 그 실패를 내보내고 다시 읽어 목록을 내보낸다`() = runTest {
        val full = SQLiteFullException()
        val diskIo = SQLiteDiskIOException()
        val repository = RemoteStorageRepositoryImpl(FakeDao(rows = listOf(item.toInfo()), readErrors = listOf(full, diskIo)))
        val emitted = mutableListOf<RemoteStorageListing>()
        val job = launch { repository.getAll().take(3).toList(emitted) }

        runCurrent()
        assertEquals(listOf(RemoteStorageListing.Failed(RemoteStorageStoreFailure.STORAGE_FULL, full)), emitted)

        advanceTimeBy(1_000 + 1)
        runCurrent()
        assertEquals(RemoteStorageListing.Failed(RemoteStorageStoreFailure.DISK_IO, diskIo), emitted.last())

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(RemoteStorageListing.Loaded(listOf(item)), emitted.last())
        job.join()
    }

    @Test
    fun `DB 파일을 열지 못해 읽기에 실패하면 그 실패를 내보내고 다시 읽어 목록을 내보낸다`() = runTest {
        val error = SQLiteCantOpenDatabaseException()
        val repository = RemoteStorageRepositoryImpl(FakeDao(rows = listOf(item.toInfo()), readErrors = listOf(error)))

        assertEquals(
            listOf(RemoteStorageListing.Failed(RemoteStorageStoreFailure.DISK_IO, error), RemoteStorageListing.Loaded(listOf(item))),
            repository.getAll().take(2).toList()
        )
    }

    @Test
    fun `다시 읽기를 기다리는 동안 저장이 성공하면 타이머를 기다리지 않고 다시 읽는다`() = runTest {
        val dao = FakeDao(readErrors = listOf(SQLiteFullException(), SQLiteFullException()))
        val repository = RemoteStorageRepositoryImpl(dao)
        val emitted = mutableListOf<RemoteStorageListing>()
        val job = launch { repository.getAll().take(3).toList(emitted) }

        advanceTimeBy(1_000 + 500)
        runCurrent()
        repository.replace(item.id, item.server)
        runCurrent()

        assertEquals(RemoteStorageListing.Loaded(listOf(item)), emitted.last())
        job.join()
    }

    @Test
    fun `기기 상태가 아닌 읽기 예외는 다시 읽지 않고 전파한다`() = runTest {
        val repository = RemoteStorageRepositoryImpl(FakeDao(readErrors = listOf(SQLiteConstraintException())))

        assertTrue(runCatching { repository.getAll().toList() }.exceptionOrNull() is SQLiteConstraintException)
    }

    private fun RemoteStorageItem.toInfo() = RemoteStorageInfo(
        id = id, name = server.name, address = server.address, port = server.port, userId = server.userId, password = server.password, protocol = StoredProtocol.FTP, encoding = "UTF-8"
    )

    private class FakeDao(
        rows: List<RemoteStorageInfo> = emptyList(),
        readErrors: List<Throwable> = emptyList(),
        private val writeError: Throwable? = null
    ) : RemoteStorageInfoDao {
        private val state = MutableStateFlow(rows)
        private val pendingReadErrors = ArrayDeque(readErrors)

        override fun getAll(): Flow<List<RemoteStorageInfo>> = flow {
            pendingReadErrors.removeFirstOrNull()?.let { throw it }
            emitAll(state)
        }

        override suspend fun insert(info: RemoteStorageInfo) {
            writeError?.let { throw it }
            state.update { rows -> rows.filterNot { it.id == info.id } + info }
        }

        override suspend fun delete(info: RemoteStorageInfo) {
            writeError?.let { throw it }
            state.update { rows -> rows.filterNot { it.id == info.id } }
        }
    }
}
