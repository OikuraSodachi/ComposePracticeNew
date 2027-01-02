package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.ListingRefusal
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.DirectoryIteratorException
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException
import java.nio.file.Path

internal inline fun <T> readingDirectory(openDirectory: () -> DirectoryStream<Path>, read: (DirectoryStream<Path>) -> T): T =
    try {
        openDirectory().use(read)
    } catch (e: DirectoryIteratorException) {
        throw e.cause ?: e
    }

internal fun childFilesOf(directory: File): List<File> =
    readingDirectory({ Files.newDirectoryStream(directory.toPath()) }) { entries -> entries.map { it.toFile() } }

internal fun childFilesOrFailure(directory: File, location: String? = null, listChildren: (File) -> List<File> = ::childFilesOf): List<File> =
    try {
        listChildren(directory)
    } catch (e: IOException) {
        throw LocalFailureException(listingFailureReasonOf(e, location), e)
    }

internal fun listingFailureReasonOf(e: IOException, location: String? = null): FailureReason = when (e) {
    is NotDirectoryException -> FailureReason.FolderNotListed(ListingRefusal.NOT_FOLDER, location)
    is AccessDeniedException -> FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED, location)
    is NoSuchFileException -> FailureReason.FolderNotListed(ListingRefusal.NOT_FOUND, location)
    else -> reportedIoFailureReasonOf(e) ?: FailureReason.IoFailed(e.javaClass.simpleName)
}
