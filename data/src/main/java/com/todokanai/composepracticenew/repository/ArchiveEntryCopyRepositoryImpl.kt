package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.LocalArchiveExtraction
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import javax.inject.Inject

class ArchiveEntryCopyRepositoryImpl @Inject constructor(
    private val archiveExtraction: LocalArchiveExtraction
) : ArchiveEntryCopyRepository {
    override suspend fun extractEntries(
        selection: ArchiveEntrySelection,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = archiveExtraction.extractEntries(selection, destPath, resolveConflict, askPassword, onProgress)
}
