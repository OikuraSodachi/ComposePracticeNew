package com.todokanai.composepracticenew.data.room

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.repository.RemoteStorageRepositoryImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MyDatabaseMigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val resets = RemoteStorageResetNotices(CorruptDatabaseRecord(context), CoroutineScope(Dispatchers.Unconfined), Dispatchers.IO)
    private val databases by lazy { RemoteStorageDatabases(context, resets, Dispatchers.IO) }

    @After
    fun tearDown() {
        runBlocking { databases.current.value.closeAfterWork() }
    }

    @Test
    fun `버전 3의 서버 목록을 지우지 않고 FTP 항목으로 옮긴다`() {
        createVersion3Database()

        val listing = runBlocking { repository().getAll().first() }

        assertEquals(
            RemoteStorageListing.Loaded(listOf(RemoteStorageItem(id = 7, server = RemoteServer(name = "nas", address = "192.168.0.1", port = 2121, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("EUC-KR"))))),
            listing
        )
    }

    @Test
    fun `저장한 프로토콜 설정을 그대로 읽는다`() {
        val item = RemoteStorageItem(id = 3, server = RemoteServer(name = "nas", address = "a", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("ISO-8859-1")))
        val repository = repository()

        val listing = runBlocking {
            repository.replace(item.id, item.server)
            repository.getAll().first()
        }

        assertEquals(RemoteStorageListing.Loaded(listOf(item)), listing)
    }

    @Test
    fun `서버 목록이 없던 버전 1은 빈 목록으로 열고 초기화를 알리지 않는다`() {
        createDatabase(version = 1) { it.execSQL(CREATE_USER) }

        assertEquals(RemoteStorageListing.Loaded(emptyList()), runBlocking { repository().getAll().first() })
        assertTrue(resets.pending.value.isEmpty())
    }

    @Test
    fun `마이그레이션이 없는 버전은 목록을 지우지 않고 예외로 알린다`() = assertOpeningFailsKeepingRows(version = 2)

    @Test
    fun `더 높은 버전의 DB는 목록을 지우지 않고 예외로 알린다`() = assertOpeningFailsKeepingRows(version = 99)

    private fun assertOpeningFailsKeepingRows(version: Int) {
        createDatabase(version) { db ->
            db.execSQL("CREATE TABLE remote_storage_info (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
            db.execSQL("INSERT INTO remote_storage_info VALUES (7, 'nas')")
        }

        val failure = runCatching { runBlocking { repository().getAll().first() } }.exceptionOrNull()
        databases.current.value.database.close()

        assertTrue("$failure", failure is IllegalStateException)
        assertEquals(1, storedRowCount())
    }

    private fun repository() = RemoteStorageRepositoryImpl(RecoveringRemoteStorageInfoDao(databases, resets))

    private fun storedRowCount(): Int =
        context.openOrCreateDatabase("room_db", Context.MODE_PRIVATE, null).use { db ->
            db.rawQuery("SELECT * FROM remote_storage_info", null).use { it.count }
        }

    private fun createDatabase(version: Int, create: (SQLiteDatabase) -> Unit) {
        context.openOrCreateDatabase("room_db", Context.MODE_PRIVATE, null).use { db ->
            create(db)
            db.version = version
        }
    }

    private fun createVersion3Database() {
        createDatabase(version = 3) { db ->
            db.execSQL(CREATE_USER)
            db.execSQL(
                "CREATE TABLE remote_storage_info (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, address TEXT NOT NULL, " +
                    "port INTEGER NOT NULL, userId TEXT NOT NULL, password TEXT NOT NULL, encoding TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO remote_storage_info VALUES (7, 'nas', '192.168.0.1', 2121, 'u', 'p', 'EUC-KR')")
        }
    }

    private companion object {
        const val CREATE_USER = "CREATE TABLE room_user (number INTEGER, dummy INTEGER NOT NULL, no INTEGER, PRIMARY KEY(no))"
    }
}
