package com.todokanai.composepracticenew.data.room

import android.content.Context
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteDiskIOException
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteFullException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GuardedOpenHelperFactoryTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val corruption = DatabaseCorruption()

    @Test
    fun `DB를 만들다 저장 공간이 부족하면 롤백 실패 대신 저장 공간 부족을 던진다`() {
        val helper = openHelper(version = 1, maxPages = 10, onCreate = ::fillStorage)

        val failure = assertThrows(SQLiteException::class.java) { helper.writableDatabase }

        assertStorageFullHidingRollbackFailure(failure)
    }

    @Test
    fun `DB 버전을 올리다 저장 공간이 부족하면 롤백 실패 대신 저장 공간 부족을 던지고 데이터는 남는다`() {
        openHelper(version = 1, onCreate = ::createItem).use { it.writableDatabase }

        val failure = assertThrows(SQLiteException::class.java) {
            openHelper(version = 2, maxPages = 10, onUpgrade = ::fillStorage).writableDatabase
        }

        assertStorageFullHidingRollbackFailure(failure)
        openHelper(version = 1).use { assertEquals(1, it.writableDatabase.countItems()) }
    }

    @Test
    fun `저장 공간이 부족해 열지 못한 DB는 공간이 생기면 다시 열린다`() {
        var maxPages = 10
        val helper = openHelper(version = 1, maxPages = { maxPages }, onCreate = ::fillStorage)
        assertThrows(SQLiteFullException::class.java) { helper.writableDatabase }

        maxPages = UNLIMITED_PAGES

        helper.use { assertTrue(it.writableDatabase.isOpen) }
    }

    @Test
    fun `롤백이 성공한 열기 실패는 원래 예외를 그대로 던진다`() {
        val helper = openHelper(version = 1, onCreate = { it.execSQL("NOT SQL") })

        val failure = assertThrows(SQLiteException::class.java) { helper.writableDatabase }

        assertTrue(failure.message.orEmpty().contains("syntax error"))
    }

    @Test
    fun `트랜잭션 도중 손상으로 표시돼도 그 트랜잭션을 끝낼 수 있다`() {
        openHelper(version = 1).use { helper ->
            val database = helper.writableDatabase
            database.beginTransaction()

            corruption.mark()
            helper.writableDatabase.endTransaction()

            assertFalse(database.inTransaction())
        }
    }

    @Test
    fun `손상으로 표시된 DB는 닫은 뒤 다시 열리지 않는다`() {
        val helper = openHelper(version = 1)
        helper.writableDatabase
        corruption.mark()
        helper.close()

        assertThrows(SQLiteDatabaseCorruptException::class.java) { helper.writableDatabase }
    }

    @Test
    fun `여는 도중 손상이 드러나면 재시도에서도 열리지 않는다`() {
        var attempts = 0
        val helper = openHelper(version = 1, onCreate = {
            if (attempts++ == 0) {
                corruption.mark()
                throw SQLiteDatabaseCorruptException("corrupt")
            }
        })

        assertThrows(SQLiteDatabaseCorruptException::class.java) { helper.writableDatabase }
        assertEquals(1, attempts)
    }

    @Test
    fun `연 뒤의 콜백이 입출력 오류로 거듭 실패해도 원래 예외를 던지고 데이터를 지우지 않는다`() {
        openHelper(version = 1, onCreate = ::createItem).use { it.writableDatabase }

        val helper = openHelper(version = 1, onOpen = { throw SQLiteDiskIOException("disk I/O error") })
        assertThrows(SQLiteDiskIOException::class.java) { helper.writableDatabase }

        openHelper(version = 1).use { assertEquals(1, it.writableDatabase.countItems()) }
    }

    @Test
    fun `재시도로 여는 도중 손상으로 표시돼도 손상된 파일을 지우지 않는다`() {
        openHelper(version = 1, onCreate = ::createItem).use { it.writableDatabase }
        var attempts = 0
        val helper = openHelper(version = 1, maxPages = {
            if (attempts++ == 0) throw SQLiteDiskIOException("disk I/O error")
            corruption.mark()
            UNLIMITED_PAGES
        })

        assertThrows(SQLiteDatabaseCorruptException::class.java) { helper.writableDatabase }

        assertEquals(2, attempts)
        openHelper(version = 1, maxPages = { UNLIMITED_PAGES }, corruption = DatabaseCorruption()).use { assertEquals(1, it.writableDatabase.countItems()) }
    }

    private fun assertStorageFullHidingRollbackFailure(failure: SQLiteException) {
        assertEquals(SQLiteFullException::class.java, failure.javaClass)
        assertTrue(failure.suppressed.any { it.message.orEmpty().contains("no transaction is active") })
    }

    private fun createItem(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE item (content BLOB)")
        db.execSQL("INSERT INTO item VALUES (NULL)")
    }

    private fun fillStorage(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE filler (content BLOB)")
        db.execSQL("INSERT INTO filler VALUES (zeroblob(1000000))")
    }

    private fun SupportSQLiteDatabase.countItems(): Int =
        query("SELECT COUNT(*) FROM item").use { it.moveToFirst(); it.getInt(0) }

    private fun openHelper(
        version: Int,
        maxPages: Int = UNLIMITED_PAGES,
        onCreate: (SupportSQLiteDatabase) -> Unit = {},
        onUpgrade: (SupportSQLiteDatabase) -> Unit = {},
        onOpen: (SupportSQLiteDatabase) -> Unit = {}
    ) = openHelper(version, { maxPages }, onCreate = onCreate, onUpgrade = onUpgrade, onOpen = onOpen)

    private fun openHelper(
        version: Int,
        maxPages: () -> Int,
        corruption: DatabaseCorruption = this.corruption,
        onCreate: (SupportSQLiteDatabase) -> Unit = {},
        onUpgrade: (SupportSQLiteDatabase) -> Unit = {},
        onOpen: (SupportSQLiteDatabase) -> Unit = {}
    ): SupportSQLiteOpenHelper {
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                db.query("PRAGMA max_page_count = ${maxPages()}").use { it.moveToFirst() }
            }

            override fun onCreate(db: SupportSQLiteDatabase) = onCreate(db)

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = onUpgrade(db)

            override fun onOpen(db: SupportSQLiteDatabase) = onOpen(db)
        }
        return GuardedOpenHelperFactory(corruption).create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name("guarded_db").callback(callback).build()
        )
    }

    private companion object {
        const val UNLIMITED_PAGES = 1_000_000
    }
}
