package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveEdit
import com.todokanai.composepracticenew.datasource.ZipArchiveRewrite
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import javax.inject.Inject

/**
 * 로컬 ZIP 압축 파일 안의 항목을 고치는 ArchiveEditRepository. 고칠 수 있는 형식은 ZIP뿐이라 [ZipArchiveEdit]에 바로 맡긴다.
 * @param rewrite 고칠 수 있는 형식을 판정하는 ZipArchiveRewrite — 추가와 같은 판정을 쓴다
 * @param zipEdit ZIP 안의 항목을 고치는 ZipArchiveEdit
 */
class ArchiveEditRepositoryImpl @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
    private val zipEdit: ZipArchiveEdit,
) : ArchiveEditRepository {

    override fun canModify(archivePath: String): Boolean = rewrite.canModify(archivePath)

    override suspend fun rename(target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> =
        zipEdit.rename(target, newName, overwrite, onProgress)
}
