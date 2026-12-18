package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ZipArchiveRewrite
import javax.inject.Inject

class ArchiveModifiabilityImpl @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
) : ArchiveModifiability {

    override fun canModify(archivePath: String): Boolean = rewrite.canModify(archivePath)
}
