package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason

interface ArchiveExtractor {

    fun nameRoleOf(fileName: String): ArchiveNameRole?

    fun measure(path: String, passwords: ArchivePasswordSession, scope: ExtractionScope): ArchiveSize

    fun entries(path: String, passwords: ArchivePasswordSession): List<ArchiveEntryInfo>

    fun extract(path: String, writer: ArchiveEntryWriter, passwords: ArchivePasswordSession, tracker: ByteProgressTracker, scope: ExtractionScope)
}

data class ArchiveEntryInfo(
    val path: String,
    val kind: ArchiveEntryKind,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?,
    val isEncrypted: Boolean,
)

enum class ArchiveEntryKind {
    FOLDER,
    FOLDER_WITH_CONTENT,
    FILE,
    LINK,
}

internal val ArchiveEntryKind.isFolder: Boolean
    get() = when (this) {
        ArchiveEntryKind.FOLDER, ArchiveEntryKind.FOLDER_WITH_CONTENT -> true
        ArchiveEntryKind.FILE, ArchiveEntryKind.LINK -> false
    }

data class ArchiveSize(val knownBytes: Long, val fileCount: Int, val unknownSizeCount: Int) {
    init {
        require(knownBytes >= 0) { "아는 크기는 0 이상이어야 한다: $knownBytes" }
        require(unknownSizeCount in 0..fileCount) { "크기를 모르는 파일 수는 0 이상 파일 수 이하여야 한다: $unknownSizeCount / $fileCount" }
    }
}

internal fun knownBytesSumOf(sizes: Iterable<Long>, archiveName: String): Long =
    try {
        sizes.fold(0L, Math::addExact)
    } catch (e: ArithmeticException) {
        throw LocalFailureException(FailureReason.UnreadableArchive(archiveName), e)
    }

internal fun Collection<ArchiveExtractor>.matchOf(fileName: String): ArchiveMatch? {
    for (extractor in this) extractor.nameRoleOf(fileName)?.let { return ArchiveMatch(extractor, it) }
    return null
}

internal data class ArchiveMatch(val extractor: ArchiveExtractor, val role: ArchiveNameRole)
