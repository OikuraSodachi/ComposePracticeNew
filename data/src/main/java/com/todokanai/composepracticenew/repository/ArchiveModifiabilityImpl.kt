package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveRewrite
import javax.inject.Inject

/** 바꾸는 쓰기는 ZIP뿐이라 그 고쳐 쓰기 절차([ZipArchiveRewrite])의 판정을 그대로 쓴다. */
class ArchiveModifiabilityImpl @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
) : ArchiveModifiability {

    override fun canModify(archivePath: String): Boolean = rewrite.canModify(archivePath)
}
