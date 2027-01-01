package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.headers.HeaderReader
import net.lingala.zip4j.io.inputstream.NumberedSplitRandomAccessFile
import net.lingala.zip4j.model.Zip4jConfig
import net.lingala.zip4j.model.ZipModel
import net.lingala.zip4j.model.enums.RandomAccessFileMode
import net.lingala.zip4j.util.FileUtils
import net.lingala.zip4j.util.InternalZipConstants
import java.io.File
import java.io.RandomAccessFile

internal val UTF8_ZIP_CONFIG = Zip4jConfig(Charsets.UTF_8, InternalZipConstants.BUFF_SIZE, InternalZipConstants.USE_UTF8_FOR_PASSWORD_ENCODING_DECODING)

internal fun readZipModel(input: RandomAccessFile): ZipModel = readWholeModel(input, input::getFilePointer)

internal fun readZipModel(file: File): ZipModel =
    if (FileUtils.isNumberedSplitFile(file)) {
        NumberedSplitInput(file).use { input ->
            input.openLastSplitFileForReading()
            readWholeModel(input, input::position)
        }
    } else {
        RandomAccessFile(file, RandomAccessFileMode.READ.value).use { readZipModel(it) }
    }

private fun readWholeModel(input: RandomAccessFile, positionOf: () -> Long): ZipModel =
    HeaderReader().readAllHeaders(input, UTF8_ZIP_CONFIG).also { requireWholeListing(it, positionOf()) }

internal fun centralDirectoryStartOf(model: ZipModel): Long =
    if (model.isZip64Format) model.zip64EndOfCentralDirectoryRecord.offsetStartCentralDirectoryWRTStartDiskNumber
    else model.endOfCentralDirectoryRecord.offsetOfStartOfCentralDirectory

private fun centralDirectorySizeOf(model: ZipModel): Long =
    if (model.isZip64Format) model.zip64EndOfCentralDirectoryRecord.sizeOfCentralDirectory
    else Integer.toUnsignedLong(model.endOfCentralDirectoryRecord.sizeOfCentralDirectory)

private fun requireWholeListing(model: ZipModel, readEnd: Long) {
    val listingBytes = centralDirectorySizeOf(model)
    val readBytes = readEnd - centralDirectoryStartOf(model)
    val isWhole = when {
        model.endOfCentralDirectoryRecord.totalNumberOfEntriesInCentralDirectory == 0 -> listingBytes == 0L
        else -> readBytes == listingBytes + SIGNATURE_CHECK_BYTES || readBytes == listingBytes
    }
    if (!isWhole) throw ZipException("Central directory size $listingBytes differs from the listing read, which ended at $readEnd")
}

private class NumberedSplitInput(file: File) : NumberedSplitRandomAccessFile(file, RandomAccessFileMode.READ.value) {
    var position = 0L
        private set

    override fun seek(pos: Long) {
        super.seek(pos)
        position = pos
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val start = position
        return super.read(b, off, len).also { count -> position = start + count.coerceAtLeast(0) }
    }
}

private const val SIGNATURE_CHECK_BYTES = 4L
