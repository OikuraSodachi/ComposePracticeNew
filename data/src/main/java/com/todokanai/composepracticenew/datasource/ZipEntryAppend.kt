package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchivePassword
import net.lingala.zip4j.io.outputstream.SplitOutputStream
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipModel
import java.io.File
import java.io.RandomAccessFile

internal fun appendToZip(zip: File, password: ArchivePassword?, writeEntries: (ZipOutputStream) -> Unit) {
    val model = takeListing(zip)
    SplitOutputStream(zip).use { output ->
        output.seek(zip.length())
        unwrappingZipTask {
            ZipOutputStream(output, password?.value?.toCharArray(), UTF8_ZIP_CONFIG, model).use(writeEntries)
        }
    }
}

private fun takeListing(zip: File): ZipModel = RandomAccessFile(zip, "rw").use { file ->
    readZipModel(file).also { file.setLength(centralDirectoryStartOf(it)) }
}
