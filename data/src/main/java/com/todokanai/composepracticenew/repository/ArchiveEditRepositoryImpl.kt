package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveEdit
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import javax.inject.Inject

class ArchiveEditRepositoryImpl @Inject constructor(
    private val zipEdit: ZipArchiveEdit,
) : ArchiveEditRepository {

    override suspend fun rename(target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> =
        zipEdit.rename(target, newName, overwrite, onProgress)

    override suspend fun delete(selection: ArchiveEntrySelection, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> =
        zipEdit.delete(selection, onProgress)

    override suspend fun move(
        selection: ArchiveEntrySelection,
        destination: List<String>,
        resolveConflict: WriteConflictResolver,
        onProgress: (ProgressPhase) -> Unit,
    ): IoResult<Unit> = zipEdit.move(selection, destination, resolveConflict, onProgress)
}
