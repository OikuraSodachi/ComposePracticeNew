package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.UploadAction
import com.todokanai.composepracticenew.data.ftp.uploadActionOf
import com.todokanai.composepracticenew.datasource.LocalEntryKind
import com.todokanai.composepracticenew.datasource.entryKind
import com.todokanai.composepracticenew.datasource.localTreeTopDown
import com.todokanai.composepracticenew.datasource.slashRelativePathOf
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.FolderEntryNames
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class UploadEntryNamesRepositoryImpl @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : FolderEntryNamesRepository {

    override suspend fun folderEntryNames(paths: List<String>): List<FolderEntryNames> = withContext(ioDispatcher) {
        val job = coroutineContext.job
        paths.map(::File).filter { it.entryKind == LocalEntryKind.DIRECTORY }.flatMap { root -> entryNamesUnder(root, job) }
    }

    private fun entryNamesUnder(root: File, job: Job): List<FolderEntryNames> {
        val namesByFolder = LinkedHashMap<File, MutableList<String>>()
        root.localTreeTopDown().drop(1).forEach { entry ->
            job.ensureActive()
            if (uploadActionOf(entry.kind) !is UploadAction.Skip) namesByFolder.getOrPut(entry.file.parentFile) { mutableListOf() } += entry.file.name
        }
        return namesByFolder.map { (folder, names) -> FolderEntryNames(folderLabelOf(root, folder), names) }
    }

    private fun folderLabelOf(root: File, folder: File): String =
        root.slashRelativePathOf(folder).let { relative -> if (relative.isEmpty()) root.name else "${root.name}/$relative" }
}
