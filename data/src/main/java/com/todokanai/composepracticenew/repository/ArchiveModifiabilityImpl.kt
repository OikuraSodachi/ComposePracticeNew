package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveRewrite
import javax.inject.Inject

/**
 * 로컬 압축 파일을 바꿀 수 있는 형식인지 판정하는 ArchiveModifiability. 바꾸는 쓰기는 ZIP뿐이라 그 고쳐 쓰기 절차([ZipArchiveRewrite])의 판정을 그대로 쓴다.
 * @param rewrite 추가·고치기가 함께 쓰는 ZIP 고쳐 쓰기 절차
 */
class ArchiveModifiabilityImpl @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
) : ArchiveModifiability {

    override fun canModify(archivePath: String): Boolean = rewrite.canModify(archivePath)
}
