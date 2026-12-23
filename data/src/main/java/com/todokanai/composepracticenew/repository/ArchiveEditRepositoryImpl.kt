package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveEdit
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.IoResult
import javax.inject.Inject

class ArchiveEditRepositoryImpl @Inject constructor(
    private val zipEdit: ZipArchiveEdit,
) : ArchiveEditRepository {

    override suspend fun rename(target: ArchiveEntryTarget, newName: EntryName, overwrite: Boolean, onProgress: ProgressListener): IoResult<Unit> =
        zipEdit.rename(target, newName.value, overwrite, onProgress)

    override suspend fun delete(selection: ArchiveEntrySelection<ArchiveEntryKey>, onProgress: ProgressListener): IoResult<Unit> =
        zipEdit.delete(selection, onProgress)

    override suspend fun move(
        selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>,
        destination: List<String>,
        resolveConflict: WriteConflictResolver,
        onProgress: ProgressListener,
    ): IoResult<Unit> = zipEdit.move(selection, destination, resolveConflict, onProgress)
}
