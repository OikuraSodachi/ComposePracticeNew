package com.todokanai.composepracticenew.data.room

import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement

internal class TransactionFailures {

    private val first = ThreadLocal<SQLiteException>()

    fun record(failure: SQLiteException) {
        if (first.get() == null) first.set(failure)
    }

    fun originalOf(failure: SQLiteException): SQLiteException =
        first.get()?.takeIf { it !== failure }?.apply { addSuppressed(failure) } ?: failure

    fun clear() = first.remove()
}

internal class FailurePreservingDatabase(
    private val delegate: SupportSQLiteDatabase,
    private val failures: TransactionFailures
) : SupportSQLiteDatabase by delegate {

    override fun compileStatement(sql: String): SupportSQLiteStatement =
        FailureRecordingStatement(delegate.compileStatement(sql), ::recordInTransaction)

    override fun endTransaction() {
        try {
            delegate.endTransaction()
        } catch (rollbackFailure: SQLiteException) {
            throw failures.originalOf(rollbackFailure)
        } finally {
            if (!delegate.inTransaction()) failures.clear()
        }
    }

    private fun recordInTransaction(failure: SQLiteException) {
        if (delegate.inTransaction()) failures.record(failure)
    }
}

private class FailureRecordingStatement(
    private val delegate: SupportSQLiteStatement,
    private val record: (SQLiteException) -> Unit
) : SupportSQLiteStatement by delegate {

    override fun execute() = recording { delegate.execute() }

    override fun executeUpdateDelete(): Int = recording { delegate.executeUpdateDelete() }

    override fun executeInsert(): Long = recording { delegate.executeInsert() }

    private fun <T> recording(run: () -> T): T = recordingFailure(record, run)
}

internal inline fun <T> recordingFailure(record: (SQLiteException) -> Unit, run: () -> T): T =
    try {
        run()
    } catch (e: SQLiteException) {
        record(e)
        throw e
    }
