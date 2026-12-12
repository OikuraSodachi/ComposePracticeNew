package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveListingId
import java.io.DataOutputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/** 위치 검증(루트 밖·루트 자신)은 풀 경로를 받는 [ArchiveEntryWriter]가 한다 — 압축 해제와 같은 판정·실패로 알리도록 여기서는 검증하지 않는다. */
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

/** 위치는 내용 보기의 트리([archiveTreeOf])와 같은 판정([extractionSegmentsOf])으로 정해, 화면에서 고른 항목과 푸는 항목이 어긋나지 않게 한다. 루트의 풀 수 없는 경로 항목은 원래 경로를 그대로 넘긴다 — 쓰기 도우미가 압축 해제와 같이 풀 수 없는 경로로 실패에 넣도록. */
internal fun selectedEntryPathsOf(entries: List<ArchiveEntryInfo>, folderNames: List<String>, keys: Set<ArchiveEntryKey>): Map<Int, String> {
    val paths = HashMap<Int, String>()
    entries.forEachIndexed { index, entry ->
        val segments = extractionSegmentsOf(entry.path)
        if (segments == null) {
            if (folderNames.isEmpty() && ArchiveEntryKey.Item(index) in keys) paths[index] = entry.path
            return@forEachIndexed
        }
        val relative = relativeSegmentsOf(segments, folderNames) ?: return@forEachIndexed
        if (isSelected(index, entry.kind, relative, keys)) paths[index] = relative.joinToString("/")
    }
    return paths
}

private fun relativeSegmentsOf(segments: List<String>, folderNames: List<String>): List<String>? =
    segments.takeIf { it.size > folderNames.size && it.subList(0, folderNames.size) == folderNames }?.drop(folderNames.size)

private fun isSelected(index: Int, kind: ArchiveEntryKind, relative: List<String>, keys: Set<ArchiveEntryKey>): Boolean =
    if (relative.size == 1 && kind != ArchiveEntryKind.FOLDER) ArchiveEntryKey.Item(index) in keys
    else ArchiveEntryKey.Folder(relative.first()) in keys

internal fun listingIdOf(entries: List<ArchiveEntryInfo>): ArchiveListingId {
    val digest = MessageDigest.getInstance("SHA-256")
    // 목록 전체를 메모리에 모으지 않고 바로 해시에 흘려 넣는다
    DataOutputStream(DigestOutputStream(DiscardingOutputStream, digest)).use { out ->
        out.writeInt(entries.size)
        for (entry in entries) {
            val path = entry.path.toByteArray(Charsets.UTF_8)
            // 길이를 앞에 붙여 이웃 항목과의 경계가 모호하지 않게 한다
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
