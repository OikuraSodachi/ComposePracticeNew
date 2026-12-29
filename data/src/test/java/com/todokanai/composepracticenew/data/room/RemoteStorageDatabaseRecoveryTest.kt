package com.todokanai.composepracticenew.data.room

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteDiskIOException
import androidx.room.withTransaction
import com.todokanai.composepracticenew.model.RemoteStorageReset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteStorageDatabaseRecoveryTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val resets = newResets()
    private val databases by lazy { RemoteStorageDatabases(context, resets, Dispatchers.IO) }
    private val dao by lazy { RecoveringRemoteStorageInfoDao(databases, resets) }
    private val nas = RemoteStorageInfo(id = 1, name = "nas", address = "a", port = 21, userId = "u", password = "p", protocol = StoredProtocol.FTP, encoding = "UTF-8")
    private val office = nas.copy(id = 2, name = "office")

    @After
    fun close() {
        runBlocking { databases.current.value.closeAfterWork() }
        scope.cancel()
    }

    @Test
    fun `손상된 파일은 빈 목록으로 바뀌고 초기화를 한 번 알린다`() = runBlocking {
        writeCorruptFile()

        withTimeout(TIMEOUT_MS) {
            assertEquals(emptyList<RemoteStorageInfo>(), dao.getAll().first())
            assertEquals(emptyList<RemoteStorageInfo>(), dao.getAll().first())
        }

        assertEquals(listOf(RemoteStorageReset), resets.pending.value.map { it.content })
    }

    @Test
    fun `손상된 파일에 저장하면 초기화한 목록에 저장되고 초기화를 알린다`() = runBlocking {
        writeCorruptFile()

        withTimeout(TIMEOUT_MS) {
            dao.insert(nas)
            assertEquals(listOf(nas), dao.getAll().first())
        }

        assertEquals(listOf(RemoteStorageReset), resets.pending.value.map { it.content })
    }

    @Test
    fun `손상으로 표시되면 열려 있던 목록이 비고 이후 저장이 그 목록에 나타난다`() = runBlocking {
        withTimeout(TIMEOUT_MS) {
            dao.insert(nas)
            val seen = mutableListOf<List<RemoteStorageInfo>>()
            val listing = async(Dispatchers.IO) {
                dao.getAll().first { rows ->
                    seen += rows
                    if (rows == listOf(nas)) databases.current.value.corruption.mark()
                    if (rows.isEmpty()) dao.insert(office)
                    rows == listOf(office)
                }
            }

            assertEquals(listOf(office), listing.await())
            assertTrue(emptyList<RemoteStorageInfo>() in seen)
        }

        assertEquals(listOf(RemoteStorageReset), resets.pending.value.map { it.content })
    }

    @Test
    fun `손상이 없으면 초기화를 알리지 않는다`() = runBlocking {
        withTimeout(TIMEOUT_MS) {
            dao.insert(nas)
            assertEquals(listOf(nas), dao.getAll().first())
        }

        assertEquals(emptyList<RemoteStorageReset>(), resets.pending.value.map { it.content })
    }

    @Test
    fun `쓰기 트랜잭션에서 손상이 드러나면 초기화한 목록에 저장되고 초기화를 알린다`() = runBlocking {
        createDatabaseWithCorruptTable()

        withTimeout(TIMEOUT_MS) {
            dao.insert(office)
            assertEquals(listOf(office), dao.getAll().first())
        }

        assertEquals(listOf(RemoteStorageReset), resets.pending.value.map { it.content })
    }

    @Test
    fun `읽기와 쓰기가 동시에 손상을 만나도 한 번만 초기화하고 저장한 항목은 모두 남는다`() = runBlocking {
        createDatabaseWithCorruptTable()
        val items = (1L..8L).map { nas.copy(id = it) }

        withTimeout(TIMEOUT_MS) {
            val reads = items.map { async(Dispatchers.IO) { dao.getAll().first() } }
            val writes = items.map { async(Dispatchers.IO) { dao.insert(it) } }
            (reads + writes).awaitAll()
            assertEquals(items, dao.getAll().first().sortedBy { it.id })
        }

        assertEquals(listOf(RemoteStorageReset), resets.pending.value.map { it.content })
    }

    @Test
    fun `새 DB도 손상되면 되풀이하지 않고 손상으로 실패한다`() = runBlocking {
        scope.launch { databases.current.collect { it.corruption.mark() } }

        withTimeout(TIMEOUT_MS) {
            assertTrue(runCatching { dao.insert(nas) }.exceptionOrNull() is SQLiteDatabaseCorruptException)
            assertTrue(runCatching { dao.getAll().first() }.exceptionOrNull() is SQLiteDatabaseCorruptException)
        }

        assertEquals(emptyList<RemoteStorageReset>(), resets.pending.value.map { it.content })
    }

    @Test
    fun `손상으로 표시된 DB에는 저장하지 않고 새 DB에 저장한다`() = runBlocking {
        withTimeout(TIMEOUT_MS) {
            dao.insert(nas)
            databases.current.value.corruption.mark()

            dao.insert(office)

            assertEquals(listOf(office), dao.getAll().first())
        }
    }

    @Test
    fun `쓰는 사이 손상으로 표시된 DB의 저장은 성공으로 보지 않고 새 DB에 다시 저장한다`() = runBlocking {
        withTimeout(TIMEOUT_MS) {
            dao.insert(nas)
            val opened = databases.current.value
            val holding = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            launch(Dispatchers.IO) {
                opened.database.withTransaction {
                    holding.complete(Unit)
                    release.await()
                }
            }
            holding.await()
            val saving = async(Dispatchers.Unconfined) { dao.insert(office) }

            opened.corruption.mark()
            release.complete(Unit)
            saving.await()

            assertEquals(listOf(office), dao.getAll().first())
        }
    }

    @Test
    fun `손상된 파일을 치우지 못하면 입출력 오류로 실패하고 초기화를 알리지 않는다`() = runBlocking {
        writeCorruptFile()
        File(recordFile, "blocker").apply { mkdirs() }

        val failure = withTimeout(TIMEOUT_MS) { runCatching { dao.insert(nas) }.exceptionOrNull() }

        assertTrue("$failure", failure is SQLiteDiskIOException)
        assertTrue(context.getDatabasePath("room_db").exists())
        assertEquals(emptyList<RemoteStorageReset>(), resets.pending.value.map { it.content })
    }

    @Test
    fun `알리기 전에 앱이 끝나면 다음 실행에서 알리고 다 보여 준 뒤에는 다시 알리지 않는다`() = runBlocking {
        writeCorruptFile()
        withTimeout(TIMEOUT_MS) { dao.insert(nas) }

        val nextRun = newResets().apply { onDatabaseAccessSucceeded() }
        assertEquals(listOf(RemoteStorageReset), nextRun.pending.value.map { it.content })

        nextRun.pending.value.single().id.let { nextRun.claim(it); nextRun.complete(it) }
        withTimeout(TIMEOUT_MS) { while (recordFile.exists()) delay(10) }

        val laterRun = newResets().apply { onDatabaseAccessSucceeded() }
        assertEquals(emptyList<RemoteStorageReset>(), laterRun.pending.value.map { it.content })
    }

    @Test
    fun `먼저 난 초기화를 다 보여 줘도 보여 주는 중인 다음 초기화의 표시는 남는다`() = runBlocking {
        val first = resetAndClaim()
        val second = resetAndClaim()

        resets.complete(first)
        scope.coroutineContext.job.children.toList().joinAll()
        assertTrue(recordFile.exists())

        resets.complete(second)
        scope.coroutineContext.job.children.toList().joinAll()
        assertFalse(recordFile.exists())
    }

    private suspend fun resetAndClaim(): Long {
        writeCorruptFile()
        resets.moveAway(context.getDatabasePath("room_db"))
        resets.onDatabaseAccessSucceeded()
        return resets.pending.value.single().id.also { resets.claim(it) }
    }

    private val recordFile get() = File(context.noBackupFilesDir, "room_db_corrupt")

    private fun newResets() = RemoteStorageResetNotices(CorruptDatabaseRecord(context), scope, Dispatchers.IO)

    private fun writeCorruptFile() {
        context.getDatabasePath("room_db").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8192) { 0x5A })
        }
    }

    private suspend fun createDatabaseWithCorruptTable() {
        val file = context.getDatabasePath("room_db")
        RemoteStorageDatabases(context, resets, Dispatchers.IO).current.value.run {
            database.remoteStorageInfoDao().insert(nas)
            closeAfterWork()
        }
        val (rootPage, pageSize) = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            db.rawQuery("SELECT rootpage FROM sqlite_master WHERE name = 'remote_storage_info'", null)
                .use { it.moveToFirst(); it.getLong(0) } to db.pageSize
        }
        RandomAccessFile(file, "rw").use {
            it.seek((rootPage - 1) * pageSize)
            it.write(ByteArray(pageSize.toInt()) { 0x5A })
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
