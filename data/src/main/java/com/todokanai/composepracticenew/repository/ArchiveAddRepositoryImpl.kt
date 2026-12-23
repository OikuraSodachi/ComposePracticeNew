package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveAppend
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NonEmptySet
import javax.inject.Inject

class ArchiveAddRepositoryImpl @Inject constructor(
    private val zipAppend: ZipArchiveAppend
) : ArchiveAddRepository {

    override suspend fun addFiles(
        sources: NonEmptySet<String>,
        archivePath: String,
        folderNames: List<String>,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = zipAppend.addFiles(sources, archivePath, folderNames, resolveConflict, askPassword, onProgress)
}
