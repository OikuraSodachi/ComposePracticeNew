package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.LocalArchiveCompression
import com.todokanai.composepracticenew.datasource.LocalArchiveExtraction
import com.todokanai.composepracticenew.datasource.LocalEntryMutator
import com.todokanai.composepracticenew.datasource.LocalTreeTransfer
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.UnzipTarget
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileActionRepositoryImpl @Inject constructor(
    private val treeTransfer: LocalTreeTransfer,
    private val archiveCompression: LocalArchiveCompression,
    private val archiveExtraction: LocalArchiveExtraction,
    private val entryMutator: LocalEntryMutator
) : FileActionRepository {
    override suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener) =
        archiveCompression.compress(targetFiles, parentPath, baseName.value, format, password, onProgress)
    override fun supportedArchiveFormats() = archiveCompression.supportedFormats()
    override suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) =
        treeTransfer.copy(targetFiles, targetPath, resolveConflict, onProgress)
    override suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken) = entryMutator.rename(targetFile, newName.value, onNameTaken)
    override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = entryMutator.delete(targetFiles, onProgress)
    override suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) =
        treeTransfer.move(targetFiles, targetPath, resolveConflict, onProgress)
    override suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener) =
        archiveExtraction.unzip(target.openPath, destPath, layout, resolveConflict, askPassword, onProgress)
    override fun extractionTargetOf(paths: Set<String>) = archiveExtraction.extractionTargetOf(paths)
    override suspend fun makeDirectory(parentPath: String, name: EntryName) = entryMutator.makeDirectory(parentPath, name.value)
}
