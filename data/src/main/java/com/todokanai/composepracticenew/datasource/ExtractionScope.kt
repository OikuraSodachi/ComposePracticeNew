package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ArchiveListingId
import java.io.DataOutputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

sealed interface ExtractionScope {

    fun pathOf(index: Int, entryPath: String): String?

    data object Whole : ExtractionScope {
        override fun pathOf(index: Int, entryPath: String): String = entryPath
    }

    class Selected(private val paths: Map<Int, String>) : ExtractionScope {

        val indices: IntArray get() = paths.keys.sorted().toIntArray()

        override fun pathOf(index: Int, entryPath: String): String? = paths[index]
    }
}

internal fun selectedEntryPathsOf(entries: List<ArchiveEntryInfo>, folderPath: ArchiveFolderPath, keys: Set<ArchiveEntryKey>): Map<Int, String> {
    val paths = HashMap<Int, String>()
    entries.forEachIndexed { index, entry ->
        val segments = extractionSegmentsOf(entry.path)
        if (segments == null) {
            if (folderPath.isRoot && ArchiveEntryKey.UnsafePath(index) in keys) paths[index] = entry.path
            return@forEachIndexed
        }
        val relative = relativeSegmentsOf(segments, folderPath.names) ?: return@forEachIndexed
        if (isSelected(index, entry.kind, relative, keys)) paths[index] = relative.joinToString("/")
    }
    return paths
}

private fun relativeSegmentsOf(segments: List<String>, folderNames: List<String>): List<String>? =
    segments.takeIf { it.size > folderNames.size && it.subList(0, folderNames.size) == folderNames }?.drop(folderNames.size)

private fun isSelected(index: Int, kind: ArchiveEntryKind, relative: List<String>, keys: Set<ArchiveEntryKey>): Boolean =
    if (relative.size == 1 && !kind.isFolder) ArchiveEntryKey.Item(index) in keys
    else ArchiveEntryKey.Folder(relative.first()) in keys

internal fun listingIdOf(entries: List<ArchiveEntryInfo>): ArchiveListingId {
    val digest = MessageDigest.getInstance("SHA-256")
    DataOutputStream(DigestOutputStream(DiscardingOutputStream, digest)).use { out ->
        out.writeInt(entries.size)
        for (entry in entries) {
            val path = entry.path.toByteArray(Charsets.UTF_8)
            out.writeInt(path.size)
            out.write(path)
            out.writeInt(entry.kind.ordinal)
            out.writeLong(entry.sizeBytes ?: -1L)
            out.writeLong(entry.lastModifiedMillis ?: Long.MIN_VALUE)
            out.writeBoolean(entry.isEncrypted)
        }
    }
    return ArchiveListingId(digest.digest().joinToString("") { "%02x".format(it) })
}

private object DiscardingOutputStream : OutputStream() {
    override fun write(b: Int) {}
    override fun write(b: ByteArray, off: Int, len: Int) {}
}
