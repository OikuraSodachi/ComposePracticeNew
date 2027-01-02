package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.repository.ProgressListener
import kotlinx.coroutines.CoroutineDispatcher
import java.io.File
import javax.inject.Inject

class LocalArchiveCompression internal constructor(
    private val compressors: Map<ArchiveFormat, @JvmSuppressWildcards ArchiveCompressor>,
    private val freeSpaceOf: (File) -> Long,
    private val leftovers: LeftoverDiscarder,
    private val ioDispatcher: CoroutineDispatcher
) {

    @Inject constructor(
        compressors: Map<ArchiveFormat, @JvmSuppressWildcards ArchiveCompressor>,
        leftovers: LeftoverDiscarder,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(compressors, LocalFileChecks::freeSpaceOf, leftovers, ioDispatcher)

    fun supportedFormats(): Set<ArchiveFormat> = compressors.keys

    suspend fun compress(
        targetFiles: Set<String>,
        parentPath: String,
        baseName: String,
        format: ArchiveFormat,
        password: ArchivePassword?,
        onProgress: ProgressListener
    ): IoResult<Unit> = localOperation(ioDispatcher) {
        val compressor = compressors[format] ?: return@localOperation IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(format.extension))
        compressEntries(compressor, targetFiles, File(parentPath, "$baseName${format.extension}"), password, onProgress)
    }

    private fun compressEntries(compressor: ArchiveCompressor, targetFiles: Set<String>, desired: File, password: ArchivePassword?, onProgress: ProgressListener): IoResult<Unit> {
        val collected = collectArchiveSources(targetFiles).skippingRefused(compressor::refusalOf)
        val entries = collected.entries
        val skipped = collected.skipped
        if (entries.isEmpty()) {
            return if (skipped.isEmpty()) IoResult.ItemFailed(FailureReason.NothingToCompress)
                   else IoResult.PartiallyFailed(skipped)
        }
        val files = entries.filterIsInstance<ArchiveSource.Regular>()
        val totalBytes = files.sumOf { it.bytes }
        checkDiskSpace(totalBytes, freeSpaceOf(desired.parentFile ?: desired))
            ?.let { return IoResult.ItemFailed(it) }
        val tracker = ByteProgressTracker(totalBytes, files.size, onProgress)
        tracker.reportStart()
        val output = createUniqueFile(desired)
        leftovers.deletingUnlessCompleted(output) {
            compressor.write(entries, output, password, tracker)
            tracker.reportReadyToCommit()
        }.valueOr { return it }
        return if (skipped.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(skipped)
    }

    private fun createUniqueFile(desired: File): File =
        generateSequence(0) { it + 1 }
            .map { index -> numberedFile(desired, index) }
            .first { it.createNewFile() }

    private fun numberedFile(desired: File, index: Int): File {
        if (index == 0) return desired
        val baseNameEnd = FileNameParts.baseNameEnd(desired.name)
        return File(desired.parentFile, FileNameParts.numbered(desired.name.substring(0, baseNameEnd), desired.name.substring(baseNameEnd), index))
    }
}
