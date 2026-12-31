package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.data.FileEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalFileDataSource @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    suspend fun listFiles(path: String): IoResult<List<FileEntry>> = withContext(ioDispatcher) {
        localIo { IoResult.Success(childFilesOrFailure(File(path)).map { entryOf(it) }) }
    }

    suspend fun checkListable(path: String): IoResult<Unit> = withContext(ioDispatcher) {
        localIo(describe = { listingFailureReasonOf(it) }) {
            Files.newDirectoryStream(Paths.get(path)).close()
            IoResult.Done
        }
    }

    fun entryOf(file: File, walkedAttrs: BasicFileAttributes? = null): FileEntry {
        val attrs = walkedAttrs?.takeUnless { it.isSymbolicLink } ?: attributesOf(file)
        return FileEntry(
            name = file.name,
            path = file.absolutePath,
            isDirectory = attrs?.isDirectory ?: file.isDirectory,
            size = attrs?.takeIf { it.isRegularFile }?.size(),
            lastModifiedMillis = attrs?.lastModifiedTime()?.toMillis() ?: file.lastModified()
        )
    }

    private fun attributesOf(file: File): BasicFileAttributes? = try {
        Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
    } catch (e: IOException) {
        null
    }
}
