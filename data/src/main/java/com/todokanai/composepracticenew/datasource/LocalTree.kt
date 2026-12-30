package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption

internal enum class LocalEntryKind {
    DIRECTORY,
    LINK,
    FILE
}

internal val File.entryKind: LocalEntryKind
    get() = when {
        Files.isSymbolicLink(toPath()) -> LocalEntryKind.LINK
        Files.isDirectory(toPath(), LinkOption.NOFOLLOW_LINKS) -> LocalEntryKind.DIRECTORY
        else -> LocalEntryKind.FILE
    }

internal fun File.isAncestorOf(entry: File): Boolean = entry.toPath() != toPath() && entry.toPath().startsWith(toPath())

internal sealed interface LocalTreeEntryKind {

    data object Directory : LocalTreeEntryKind

    class UnlistedDirectory(private val error: IOException) : LocalTreeEntryKind {
        fun reason(location: String? = null): FailureReason = listingFailureReasonOf(error, location)
    }

    data object Link : LocalTreeEntryKind

    data object RegularFile : LocalTreeEntryKind

    val entryKind: LocalEntryKind
        get() = when (this) {
            Directory, is UnlistedDirectory -> LocalEntryKind.DIRECTORY
            Link -> LocalEntryKind.LINK
            RegularFile -> LocalEntryKind.FILE
        }
}

internal class LocalTreeEntry(val file: File, val kind: LocalTreeEntryKind)

internal fun File.localTreeTopDown(listChildren: (File) -> List<File> = ::childFilesOf): Sequence<LocalTreeEntry> =
    sequence { visitTree(this@localTreeTopDown, topDown = true, listChildren) }

internal fun File.localTreeBottomUp(): Sequence<LocalTreeEntry> = sequence { visitTree(this@localTreeBottomUp, topDown = false, ::childFilesOf) }

private suspend fun SequenceScope<LocalTreeEntry>.visitTree(file: File, topDown: Boolean, listChildren: (File) -> List<File>) {
    var children = emptyList<File>()
    val kind = when (file.entryKind) {
        LocalEntryKind.DIRECTORY -> try {
            children = listChildren(file)
            LocalTreeEntryKind.Directory
        } catch (e: IOException) {
            LocalTreeEntryKind.UnlistedDirectory(e)
        }
        LocalEntryKind.LINK -> LocalTreeEntryKind.Link
        LocalEntryKind.FILE -> LocalTreeEntryKind.RegularFile
    }
    val entry = LocalTreeEntry(file, kind)
    if (topDown) yield(entry)
    children.forEach { visitTree(it, topDown, listChildren) }
    if (!topDown) yield(entry)
}

internal fun unsupportedLinkUnder(root: File, link: File): FailedItem = failedItemUnder(root, link, FailureReason.UnsupportedLink())

internal fun unlistedFolderUnder(root: File, folder: File, kind: LocalTreeEntryKind.UnlistedDirectory): FailedItem = failedItemUnder(root, folder, kind.reason())

private fun failedItemUnder(root: File, file: File, reason: FailureReason): FailedItem {
    val base = root.absoluteFile.parentFile ?: root.absoluteFile
    return FailedItem(base.slashRelativePathOf(file.absoluteFile), reason)
}
