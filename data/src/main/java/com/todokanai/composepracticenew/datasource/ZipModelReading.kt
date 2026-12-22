package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.headers.HeaderReader
import net.lingala.zip4j.model.Zip4jConfig
import net.lingala.zip4j.model.ZipModel
import net.lingala.zip4j.util.InternalZipConstants
import java.io.RandomAccessFile

internal val UTF8_ZIP_CONFIG = Zip4jConfig(Charsets.UTF_8, InternalZipConstants.BUFF_SIZE, InternalZipConstants.USE_UTF8_FOR_PASSWORD_ENCODING_DECODING)

internal fun readZipModel(input: RandomAccessFile): ZipModel = HeaderReader().readAllHeaders(input, UTF8_ZIP_CONFIG)

internal fun centralDirectoryStartOf(model: ZipModel): Long =
    if (model.isZip64Format) model.zip64EndOfCentralDirectoryRecord.offsetStartCentralDirectoryWRTStartDiskNumber
    else model.endOfCentralDirectoryRecord.offsetOfStartOfCentralDirectory
