package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.FailureReason
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import java.io.File
import java.io.OutputStream
import javax.inject.Inject

class ZipArchiveCompressor @Inject constructor() : ArchiveCompressor {

    override fun refusalOf(source: ArchiveSource): FailureReason? = zipRefusalOf(source)

    override fun write(entries: List<ArchiveSource>, output: File, password: ArchivePassword?, tracker: ByteProgressTracker) {
        writeZip(entries, output.outputStream(), password, tracker)
        requireReopenable(output, FailureReason.CreatedArchiveNotReopenable(output.name))
    }
}

internal fun writeZip(entries: List<ArchiveSource>, output: OutputStream, password: ArchivePassword?, tracker: ByteProgressTracker) {
    output.use {
        ZipOutputStream(it, password?.value?.toCharArray()).use { zos ->
            entries.forEach { source -> writeZipSource(zos, source.name, source, password != null, tracker) }
        }
    }
}
