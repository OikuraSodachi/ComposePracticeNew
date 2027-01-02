package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.UnzipTarget
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.WriteConflictResolver

object UnexpectedFileActions : FileActionRepository {
    override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener) = unexpected("compressAction")
    override fun supportedArchiveFormats() = unexpected("supportedArchiveFormats")
    override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = unexpected("copyAction")
    override suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken) = unexpected("renameFile")
    override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = unexpected("deleteFiles")
    override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) = unexpected("moveFile")
    override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) = unexpected("unzipAction")
    override fun extractionTargetOf(paths: Set<String>) = unexpected("extractionTargetOf")
    override suspend fun makeDirectory(parentPath: String, name: EntryName) = unexpected("makeDirectory")

    private fun unexpected(function: String): Nothing = throw AssertionError("예상하지 못한 파일 작업: $function")
}
