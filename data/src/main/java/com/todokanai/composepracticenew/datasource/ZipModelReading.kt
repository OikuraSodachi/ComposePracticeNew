package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.headers.HeaderReader
import net.lingala.zip4j.headers.HeaderSignature
import net.lingala.zip4j.io.inputstream.NumberedSplitRandomAccessFile
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.Zip4jConfig
import net.lingala.zip4j.model.ZipModel
import net.lingala.zip4j.model.enums.RandomAccessFileMode
import net.lingala.zip4j.util.FileUtils
import net.lingala.zip4j.util.InternalZipConstants
import net.lingala.zip4j.util.RawIO
import java.io.EOFException
import java.io.File
import java.io.RandomAccessFile

internal val UTF8_ZIP_CONFIG = Zip4jConfig(Charsets.UTF_8, InternalZipConstants.BUFF_SIZE, InternalZipConstants.USE_UTF8_FOR_PASSWORD_ENCODING_DECODING)

internal fun readZipModel(input: RandomAccessFile): ZipModel =
    HeaderReader().readAllHeaders(input, UTF8_ZIP_CONFIG).also { requireWholeListing(it, input) }

internal fun readZipModel(file: File): ZipModel =
    openZipForHeaderReading(file).use { input -> readZipModel(input).also { requireDecodedNames(it, input) } }

private fun openZipForHeaderReading(file: File): RandomAccessFile =
    if (FileUtils.isNumberedSplitFile(file)) {
        NumberedSplitZipInput(file, FileUtils.getAllSortedNumberedSplitFiles(file)).apply { openLastSplitFileForReading() }
    } else {
        SingleZipInput(file)
    }

private class SingleZipInput(file: File) : RandomAccessFile(file, RandomAccessFileMode.READ.value) {

    private val archiveBytes = length()

    override fun seek(pos: Long) {
        requirePositionInArchive(pos in 0..archiveBytes, pos)
        super.seek(pos)
    }
}

private class NumberedSplitZipInput(first: File, parts: Array<File>) : NumberedSplitRandomAccessFile(first, RandomAccessFileMode.READ.value, parts) {

    private val seekableBytes = first.length() * parts.size

    override fun seek(pos: Long) {
        requirePositionInArchive(pos in 0 until seekableBytes, pos)
        super.seek(pos)
    }

    override fun seekInCurrentPart(pos: Long) {
        requirePositionInArchive(pos >= 0, pos)
        super.seekInCurrentPart(pos)
    }
}

private fun requirePositionInArchive(isInArchive: Boolean, pos: Long) {
    if (!isInArchive) throw ZipException("Position outside the archive: $pos")
}

internal fun centralDirectoryStartOf(model: ZipModel): Long =
    if (model.isZip64Format) model.zip64EndOfCentralDirectoryRecord.offsetStartCentralDirectoryWRTStartDiskNumber
    else model.endOfCentralDirectoryRecord.offsetOfStartOfCentralDirectory

private fun centralDirectorySizeOf(model: ZipModel): Long =
    if (model.isZip64Format) model.zip64EndOfCentralDirectoryRecord.sizeOfCentralDirectory
    else Integer.toUnsignedLong(model.endOfCentralDirectoryRecord.sizeOfCentralDirectory)

private fun requireWholeListing(model: ZipModel, input: RandomAccessFile) {
    val readBytes = model.centralDirectory.fileHeaders.sumOf(::centralHeaderBytesOf)
    val unreadBytes = centralDirectorySizeOf(model) - readBytes
    if (unreadBytes == 0L || isDigitalSignature(input, centralDirectoryStartOf(model) + readBytes, unreadBytes)) return
    throw ZipException("Central directory size differs from the entries read by $unreadBytes bytes")
}

private fun centralHeaderBytesOf(header: FileHeader): Long =
    CENTRAL_HEADER_BYTES + header.fileNameLength + header.extraFieldLength + header.fileCommentLength

private fun requireDecodedNames(model: ZipModel, input: RandomAccessFile) {
    var headerStart = centralDirectoryStartOf(model)
    model.centralDirectory.fileHeaders.forEach { header ->
        if (UNDECODABLE_MARK in header.fileName && !isNameStoredAt(headerStart + CENTRAL_HEADER_BYTES, header, input)) {
            throw LocalFailureException(FailureReason.ArchiveEntryNameUnreadable)
        }
        headerStart += centralHeaderBytesOf(header)
    }
}

private fun isNameStoredAt(position: Long, header: FileHeader, input: RandomAccessFile): Boolean {
    val stored = ByteArray(header.fileNameLength)
    input.seek(position)
    input.readFully(stored)
    return stored.contentEquals(header.fileName.toByteArray(Charsets.UTF_8))
}

private fun isDigitalSignature(input: RandomAccessFile, start: Long, length: Long): Boolean {
    if (length < DIGITAL_SIGNATURE_HEADER_BYTES) return false
    val rawIO = RawIO()
    return try {
        input.seek(start)
        rawIO.readIntLittleEndian(input).toLong() == HeaderSignature.DIGITAL_SIGNATURE.value &&
            rawIO.readShortLittleEndian(input) + DIGITAL_SIGNATURE_HEADER_BYTES == length
    } catch (_: EOFException) {
        false
    }
}

private const val CENTRAL_HEADER_BYTES = 46L
private const val DIGITAL_SIGNATURE_HEADER_BYTES = 6L
private const val UNDECODABLE_MARK = '\uFFFD'
