package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveAppend
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import javax.inject.Inject

class ArchiveAddRepositoryImpl @Inject constructor(
    private val zipAppend: ZipArchiveAppend
) : ArchiveAddRepository {

    override suspend fun addFiles(
        sources: Set<String>,
        archivePath: String,
        folderNames: List<String>,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = zipAppend.addFiles(sources, archivePath, folderNames, resolveConflict, askPassword, onProgress)
}
