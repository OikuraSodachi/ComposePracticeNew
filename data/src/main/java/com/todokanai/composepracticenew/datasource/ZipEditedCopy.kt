package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.FailureReason
import net.lingala.zip4j.headers.HeaderReader
import net.lingala.zip4j.headers.HeaderWriter
import net.lingala.zip4j.io.outputstream.SplitOutputStream
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.Zip4jConfig
import net.lingala.zip4j.model.ZipModel
import net.lingala.zip4j.util.InternalZipConstants
import java.io.File
import java.io.RandomAccessFile

internal fun writeEditedZip(original: File, copy: File, listing: ArchiveListingId, plan: ZipEditPlan, onProcessed: (Long) -> Unit) {
    RandomAccessFile(original, "r").use { input ->
        val model = HeaderReader().readAllHeaders(input, Zip4jConfig(Charsets.UTF_8, InternalZipConstants.BUFF_SIZE, InternalZipConstants.USE_UTF8_FOR_PASSWORD_ENCODING_DECODING))
        val headers = model.centralDirectory.fileHeaders
        if (listingIdOf(headers.map(::zipEntryInfoOf)) != listing) throw LocalFailureException(FailureReason.ArchiveChangedSinceViewed(original.name))
        SplitOutputStream(copy).use { output ->
            EditedZipWriter(original.name, input, output, onProcessed).write(model, headers, plan)
        }
    }
}

internal fun maxEditedZipBytes(originalBytes: Long, infos: List<ArchiveEntryInfo>, plan: ZipEditPlan): Long {
    val withNames = originalBytes + infos.indices.sumOf { NAME_COPIES_PER_ENTRY * addedNameBytes(infos[it].path, plan.edits[it]) }
    val needsZip64 = withNames >= InternalZipConstants.ZIP_64_SIZE_LIMIT || infos.any { (it.sizeBytes ?: 0) >= InternalZipConstants.ZIP_64_SIZE_LIMIT }
    val entryFields = if (needsZip64) infos.size * ZIP64_ENTRY_FIELD_BYTES else 0L
    val endRecords = if (needsZip64 || infos.size >= InternalZipConstants.ZIP_64_NUMBER_OF_ENTRIES_LIMIT) ZIP64_END_RECORDS_BYTES else 0L
    return withNames + entryFields + endRecords
}

private fun addedNameBytes(oldPath: String, edit: ZipEntryEdit): Long = when (edit) {
    ZipEntryEdit.Keep, ZipEntryEdit.Remove -> 0L
    is ZipEntryEdit.Rename -> (edit.path.toByteArray(Charsets.UTF_8).size - oldPath.toByteArray(Charsets.UTF_8).size).coerceAtLeast(0).toLong()
}

private class EditedZipWriter(
    private val archiveName: String,
    private val input: RandomAccessFile,
    private val output: SplitOutputStream,
    private val onProcessed: (Long) -> Unit,
) {
    private val buffer = ByteArray(COPY_BUFFER_BYTES)

    fun write(model: ZipModel, headers: List<FileHeader>, plan: ZipEditPlan) {
        val ranges = entryRangesOf(headers, centralDirectoryStartOf(model))
        copyRange(0, ranges.first().start)
        ranges.forEach { writeEntry(it, headers[it.index], plan.edits[it.index]) }
        model.centralDirectory.fileHeaders = headers.filterIndexed { i, _ -> plan.edits[i] != ZipEntryEdit.Remove }
        unwrappingZipTask { HeaderWriter().finalizeZipFile(model, output, Charsets.UTF_8) }
    }

    private fun writeEntry(range: EntryRange, header: FileHeader, edit: ZipEntryEdit) {
        val localHeader = readLocalHeader(range)
        requireDataWithin(range, localHeader, header)
        val newStart = output.filePointer
        when (edit) {
            ZipEntryEdit.Remove -> onProcessed(range.end - range.start)
            ZipEntryEdit.Keep -> {
                copyRange(range.start, range.end)
                header.offsetLocalHeader = newStart
            }
            is ZipEntryEdit.Rename -> {
                val name = edit.path.toByteArray(Charsets.UTF_8)
                val contentStart = range.start + LOCAL_HEADER_BYTES + shortAt(localHeader, NAME_LENGTH_OFFSET)
                output.write(withNameLength(localHeader, name.size) + name)
                onProcessed(contentStart - range.start)
                copyRange(contentStart, range.end)
                header.offsetLocalHeader = newStart
                header.fileName = edit.path
                header.fileNameLength = name.size
            }
        }
    }

    private fun entryRangesOf(headers: List<FileHeader>, centralDirectoryStart: Long): List<EntryRange> {
        val order = headers.indices.sortedBy { headers[it].offsetLocalHeader }
        return order.mapIndexed { position, index ->
            val start = headers[index].offsetLocalHeader
            val end = order.getOrNull(position + 1)?.let { headers[it].offsetLocalHeader } ?: centralDirectoryStart
            if (end - start < LOCAL_HEADER_BYTES) throw unreadable()
            EntryRange(index, start, end)
        }
    }

    private fun centralDirectoryStartOf(model: ZipModel): Long =
        if (model.isZip64Format) model.zip64EndOfCentralDirectoryRecord.offsetStartCentralDirectoryWRTStartDiskNumber
        else model.endOfCentralDirectoryRecord.offsetOfStartOfCentralDirectory

    private fun readLocalHeader(range: EntryRange): ByteArray {
        val bytes = ByteArray(LOCAL_HEADER_BYTES)
        input.seek(range.start)
        input.readFully(bytes)
        if (!LOCAL_HEADER_SIGNATURE.indices.all { bytes[it] == LOCAL_HEADER_SIGNATURE[it] }) throw unreadable()
        return bytes
    }

    private fun requireDataWithin(range: EntryRange, localHeader: ByteArray, header: FileHeader) {
        val dataStart = range.start + LOCAL_HEADER_BYTES + shortAt(localHeader, NAME_LENGTH_OFFSET) + shortAt(localHeader, EXTRA_LENGTH_OFFSET)
        if (header.compressedSize !in 0..range.end - dataStart) throw unreadable()
    }

    private fun copyRange(start: Long, end: Long) {
        input.seek(start)
        var remaining = end - start
        while (remaining > 0) {
            val count = minOf(remaining, buffer.size.toLong()).toInt()
            input.readFully(buffer, 0, count)
            output.write(buffer, 0, count)
            onProcessed(count.toLong())
            remaining -= count
        }
    }

    private fun withNameLength(localHeader: ByteArray, length: Int): ByteArray = localHeader.copyOf().also {
        it[NAME_LENGTH_OFFSET] = length.toByte()
        it[NAME_LENGTH_OFFSET + 1] = (length shr 8).toByte()
    }

    private fun shortAt(bytes: ByteArray, offset: Int): Int = (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun unreadable() = LocalFailureException(FailureReason.UnreadableArchive(archiveName))
}

private class EntryRange(val index: Int, val start: Long, val end: Long)

private const val NAME_COPIES_PER_ENTRY = 2
private const val ZIP64_ENTRY_FIELD_BYTES = 32L
private const val ZIP64_END_RECORDS_BYTES = 76L
private const val COPY_BUFFER_BYTES = 64 * 1024
private const val LOCAL_HEADER_BYTES = 30
private const val NAME_LENGTH_OFFSET = 26
private const val EXTRA_LENGTH_OFFSET = 28
private val LOCAL_HEADER_SIGNATURE = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
