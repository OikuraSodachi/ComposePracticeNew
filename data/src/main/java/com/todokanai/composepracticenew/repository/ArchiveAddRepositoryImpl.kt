package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveAppend
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NonEmptySet
import javax.inject.Inject

class ArchiveAddRepositoryImpl @Inject constructor(
    private val zipAppend: ZipArchiveAppend
) : ArchiveAddRepository {

    override suspend fun addFiles(
        sources: NonEmptySet<String>,
        archivePath: String,
        folderPath: ArchiveFolderPath,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener
    ): IoResult<Unit> = zipAppend.addFiles(sources, archivePath, folderPath, resolveConflict, askPassword, onProgress)
}
