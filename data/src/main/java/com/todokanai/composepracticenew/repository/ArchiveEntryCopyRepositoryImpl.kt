package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.LocalArchiveExtraction
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.IoResult
import javax.inject.Inject

class ArchiveEntryCopyRepositoryImpl @Inject constructor(
    private val archiveExtraction: LocalArchiveExtraction
) : ArchiveEntryCopyRepository {
    override suspend fun extractEntries(
        selection: ArchiveEntrySelection<ArchiveEntryKey>,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = archiveExtraction.extractEntries(selection, destPath, resolveConflict, askPassword, onProgress)
}
