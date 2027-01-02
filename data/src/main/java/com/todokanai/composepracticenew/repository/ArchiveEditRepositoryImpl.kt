package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveEdit
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import javax.inject.Inject

class ArchiveEditRepositoryImpl @Inject constructor(
    private val zipEdit: ZipArchiveEdit,
) : ArchiveEditRepository {

    override suspend fun rename(target: ArchiveEntryTarget, newName: EntryName, onNameTaken: OnNameTaken, onProgress: ProgressListener): IoResult<Unit> =
        zipEdit.rename(target, newName.value, onNameTaken, onProgress)

    override suspend fun delete(selection: ArchiveEntrySelection<ArchiveEntryKey>, onProgress: ProgressListener): IoResult<Unit> =
        zipEdit.delete(selection, onProgress)

    override suspend fun move(
        selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>,
        destination: ArchiveFolderPath,
        resolveConflict: WriteConflictResolver,
        onProgress: ProgressListener,
    ): IoResult<Unit> = zipEdit.move(selection, destination, resolveConflict, onProgress)
}
