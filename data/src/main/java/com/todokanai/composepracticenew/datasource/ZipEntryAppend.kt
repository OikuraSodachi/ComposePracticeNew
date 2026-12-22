package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.io.outputstream.SplitOutputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import java.io.File
import java.io.RandomAccessFile

internal fun appendToZip(zip: File, password: String?, writeEntries: (ZipOutputStream) -> Unit) {
    val model = RandomAccessFile(zip, "r").use(::readZipModel)
    SplitOutputStream(zip).use { output ->
        output.seek(centralDirectoryStartOf(model))
        unwrappingZipTask {
            ZipOutputStream(output, password?.toCharArray(), UTF8_ZIP_CONFIG, model).use(writeEntries)
        }
    }
}
