package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import java.io.File
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardOpenOption

internal sealed interface WriteSlot<out T> {

    data class Ready<T>(val value: T) : WriteSlot<T>

    data object Skipped : WriteSlot<Nothing>

    data object Link : WriteSlot<Nothing>
}

internal inline fun <T, R> WriteSlot<T>.map(transform: (T) -> R): WriteSlot<R> = when (this) {
    is WriteSlot.Ready -> WriteSlot.Ready(transform(value))
    WriteSlot.Skipped -> WriteSlot.Skipped
    WriteSlot.Link -> WriteSlot.Link
}

internal inline fun createDirectoryResolving(dir: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<Unit> =
    createDirectoryOr(dir) { resolveExisting(dir, sourceIsDirectory = true, ask) }

internal inline fun mergeDirectoryResolving(dir: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<Unit> =
    createDirectoryOr(dir) {
        if (dir.entryKind == LocalEntryKind.DIRECTORY) WriteSlot.Ready(Unit) else resolveExisting(dir, sourceIsDirectory = true, ask)
    }

internal inline fun createDirectoryOr(dir: File, whenExists: () -> WriteSlot<Unit>): WriteSlot<Unit> {
    try {
        Files.createDirectory(dir.toPath())
        return WriteSlot.Ready(Unit)
    } catch (e: FileAlreadyExistsException) {
        return whenExists()
    }
}

internal inline fun openNewFileResolving(file: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<OutputStream> {
    try {
        return WriteSlot.Ready(Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE))
    } catch (e: FileAlreadyExistsException) {
        return resolveExisting(file, sourceIsDirectory = false, ask).map {
            Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)
        }
    }
}

internal inline fun reserveFileResolving(file: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<FileReservation> {
    try {
        Files.createFile(file.toPath())
        return WriteSlot.Ready(FileReservation.CREATED)
    } catch (e: FileAlreadyExistsException) {
        return resolveExisting(file, sourceIsDirectory = false, ask).map { FileReservation.EXISTING }
    }
}

internal enum class FileReservation {
    CREATED,

    EXISTING
}

internal inline fun resolveExisting(target: File, sourceIsDirectory: Boolean, ask: (WriteConflict) -> ConflictChoice): WriteSlot<Unit> {
    val kind = target.entryKind
    if (kind == LocalEntryKind.LINK) return WriteSlot.Link
    return if (ask(conflictOf(target, existingIsDirectory = kind == LocalEntryKind.DIRECTORY, sourceIsDirectory)) == ConflictChoice.PROCEED) WriteSlot.Ready(Unit) else WriteSlot.Skipped
}

internal fun conflictOf(target: File, existingIsDirectory: Boolean, sourceIsDirectory: Boolean): WriteConflict {
    val kind = when {
        existingIsDirectory != sourceIsDirectory -> WriteConflictKind.TypeMismatch
        sourceIsDirectory -> WriteConflictKind.Folder
        else -> WriteConflictKind.File
    }
    return WriteConflict(target.name, target.parent.orEmpty(), kind)
}
