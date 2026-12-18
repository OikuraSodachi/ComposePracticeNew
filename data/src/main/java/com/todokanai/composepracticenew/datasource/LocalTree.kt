package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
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

internal enum class LocalTreeEntryKind(val entryKind: LocalEntryKind) {
    DIRECTORY(LocalEntryKind.DIRECTORY),
    UNLISTED_DIRECTORY(LocalEntryKind.DIRECTORY),
    LINK(LocalEntryKind.LINK),
    FILE(LocalEntryKind.FILE)
}

internal class LocalTreeEntry(val file: File, val kind: LocalTreeEntryKind)

internal fun File.localTreeTopDown(): Sequence<LocalTreeEntry> = sequence { visitTree(this@localTreeTopDown, topDown = true) }

internal fun File.localTreeBottomUp(): Sequence<LocalTreeEntry> = sequence { visitTree(this@localTreeBottomUp, topDown = false) }

private suspend fun SequenceScope<LocalTreeEntry>.visitTree(file: File, topDown: Boolean) {
    val kind = file.entryKind
    val children = if (kind == LocalEntryKind.DIRECTORY) file.listFiles() else null
    val entry = LocalTreeEntry(file, treeKindOf(kind, listed = children != null))
    if (topDown) yield(entry)
    children?.forEach { visitTree(it, topDown) }
    if (!topDown) yield(entry)
}

private fun treeKindOf(kind: LocalEntryKind, listed: Boolean): LocalTreeEntryKind = when (kind) {
    LocalEntryKind.DIRECTORY -> if (listed) LocalTreeEntryKind.DIRECTORY else LocalTreeEntryKind.UNLISTED_DIRECTORY
    LocalEntryKind.LINK -> LocalTreeEntryKind.LINK
    LocalEntryKind.FILE -> LocalTreeEntryKind.FILE
}

internal fun unsupportedLinkUnder(root: File, link: File): FailedItem = failedItemUnder(root, link, FailureReason.UnsupportedLink())

internal fun unlistedFolderUnder(root: File, folder: File): FailedItem = failedItemUnder(root, folder, FailureReason.FolderUnreadable())

private fun failedItemUnder(root: File, file: File, reason: FailureReason): FailedItem {
    val base = root.absoluteFile.parentFile ?: root.absoluteFile
    return FailedItem(base.slashRelativePathOf(file.absoluteFile), reason)
}
