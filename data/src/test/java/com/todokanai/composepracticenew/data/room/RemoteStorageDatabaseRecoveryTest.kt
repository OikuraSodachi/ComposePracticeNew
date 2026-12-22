package com.todokanai.composepracticenew.data.room

import android.content.Context
import com.todokanai.composepracticenew.model.RemoteStorageReset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
class RemoteStorageDatabaseRecoveryTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val resets = RemoteStorageResetNotices()
    private val databases by lazy { RemoteStorageDatabases(context, resets) }
    private val dao by lazy { RecoveringRemoteStorageInfoDao(databases, resets) }
    private val nas = RemoteStorageInfo(id = 1, name = "nas", address = "a", port = 21, userId = "u", password = "p", protocol = StoredProtocol.FTP, encoding = "UTF-8")
    private val office = nas.copy(id = 2, name = "office")

    @After
    fun close() {
        databases.current.value.database.close()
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
    fun `쓰는 도중 손상이 드러나면 열려 있던 목록이 비고 이후 저장이 그 목록에 나타난다`() = runBlocking {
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

    private fun writeCorruptFile() {
        context.getDatabasePath("room_db").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8192) { 0x5A })
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
