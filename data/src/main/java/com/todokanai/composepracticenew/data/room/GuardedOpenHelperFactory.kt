package com.todokanai.composepracticenew.data.room

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

internal class GuardedOpenHelperFactory(private val corruption: DatabaseCorruption) : SupportSQLiteOpenHelper.Factory {

    private val framework = FrameworkSQLiteOpenHelperFactory()

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        GuardedOpenHelper(framework.create(configuration.withCorruptionMarked()), corruption)

    private fun SupportSQLiteOpenHelper.Configuration.withCorruptionMarked() =
        SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(CorruptionMarkingCallback(callback, corruption))
            .noBackupDirectory(useNoBackupDirectory)
            .allowDataLossOnRecovery(allowDataLossOnRecovery)
            .build()
}

private class CorruptionMarkingCallback(
    private val delegate: SupportSQLiteOpenHelper.Callback,
    private val corruption: DatabaseCorruption
) : SupportSQLiteOpenHelper.Callback(delegate.version) {

    override fun onConfigure(db: SupportSQLiteDatabase) = delegate.onConfigure(db)

    override fun onCreate(db: SupportSQLiteDatabase) = delegate.onCreate(db)

    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = delegate.onUpgrade(db, oldVersion, newVersion)

    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = delegate.onDowngrade(db, oldVersion, newVersion)

    override fun onOpen(db: SupportSQLiteDatabase) = delegate.onOpen(db)

    override fun onCorruption(db: SupportSQLiteDatabase) = corruption.mark()
}

private class GuardedOpenHelper(
    private val delegate: SupportSQLiteOpenHelper,
    private val corruption: DatabaseCorruption
) : SupportSQLiteOpenHelper by delegate {

    private val failures = TransactionFailures()

    override val writableDatabase: SupportSQLiteDatabase get() = guarded { delegate.writableDatabase }

    override val readableDatabase: SupportSQLiteDatabase get() = guarded { delegate.readableDatabase }

    private fun guarded(open: () -> SupportSQLiteDatabase): SupportSQLiteDatabase {
        corruption.throwIfDetected()
        return FailurePreservingDatabase(open(), failures).also { corruption.throwIfDetected() }
    }
}
