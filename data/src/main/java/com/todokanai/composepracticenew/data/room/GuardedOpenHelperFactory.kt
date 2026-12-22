package com.todokanai.composepracticenew.data.room

import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

internal class GuardedOpenHelperFactory(private val corruption: DatabaseCorruption) : SupportSQLiteOpenHelper.Factory {

    private val framework = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val openingFailures = TransactionFailures()
        return GuardedOpenHelper(framework.create(configuration.reportingTo(openingFailures)), corruption, openingFailures)
    }

    private fun SupportSQLiteOpenHelper.Configuration.reportingTo(openingFailures: TransactionFailures) =
        SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(FailureReportingCallback(callback, corruption, openingFailures))
            .noBackupDirectory(useNoBackupDirectory)
            .allowDataLossOnRecovery(allowDataLossOnRecovery)
            .build()
}

private class FailureReportingCallback(
    private val delegate: SupportSQLiteOpenHelper.Callback,
    private val corruption: DatabaseCorruption,
    private val openingFailures: TransactionFailures
) : SupportSQLiteOpenHelper.Callback(delegate.version) {

    override fun onConfigure(db: SupportSQLiteDatabase) {
        corruption.throwIfDetected()
        delegate.onConfigure(db)
    }

    override fun onCreate(db: SupportSQLiteDatabase) = recordingFailure(openingFailures::record) { delegate.onCreate(db) }

    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        recordingFailure(openingFailures::record) { delegate.onUpgrade(db, oldVersion, newVersion) }

    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
        recordingFailure(openingFailures::record) { delegate.onDowngrade(db, oldVersion, newVersion) }

    override fun onOpen(db: SupportSQLiteDatabase) =
        try {
            corruption.throwIfDetected()
            delegate.onOpen(db)
        } catch (e: SQLiteException) {
            throw OnOpenFailure(e)
        }

    override fun onCorruption(db: SupportSQLiteDatabase) = corruption.mark()
}

private class OnOpenFailure(override val cause: SQLiteException) : RuntimeException(cause)

private class GuardedOpenHelper(
    private val delegate: SupportSQLiteOpenHelper,
    private val corruption: DatabaseCorruption,
    private val openingFailures: TransactionFailures
) : SupportSQLiteOpenHelper by delegate {

    private val failures = TransactionFailures()

    @Volatile
    private var opened: SupportSQLiteDatabase? = null

    override val writableDatabase: SupportSQLiteDatabase get() = guarded { delegate.writableDatabase }

    override val readableDatabase: SupportSQLiteDatabase get() = guarded { delegate.readableDatabase }

    private fun guarded(open: () -> SupportSQLiteDatabase): SupportSQLiteDatabase {
        if (opened?.isOpen != true) corruption.throwIfDetected()
        val database = preservingOpeningFailure(open).also { opened = it }
        return FailurePreservingDatabase(database, failures)
    }

    private fun preservingOpeningFailure(open: () -> SupportSQLiteDatabase): SupportSQLiteDatabase =
        try {
            open()
        } catch (e: OnOpenFailure) {
            throw e.cause
        } catch (openFailure: SQLiteException) {
            throw openingFailures.originalOf(openFailure)
        } finally {
            openingFailures.clear()
        }
}
