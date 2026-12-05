package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveEdit
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import javax.inject.Inject

/**
 * 로컬 ZIP 압축 파일 안의 항목을 고치는 ArchiveEditRepository. 고칠 수 있는 형식은 ZIP뿐이라 [ZipArchiveEdit]에 바로 맡긴다.
 * @param zipEdit ZIP 안의 항목을 고치는 ZipArchiveEdit
 */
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
