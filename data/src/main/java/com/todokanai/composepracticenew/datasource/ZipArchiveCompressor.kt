package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import java.io.File
import javax.inject.Inject

class ZipArchiveCompressor @Inject constructor() : ArchiveCompressor {

    override fun refusalOf(source: ArchiveSource): FailureReason? = zipRefusalOf(source)

    override fun write(entries: List<ArchiveSource>, output: File, password: String?, tracker: ByteProgressTracker) {
        ZipOutputStream(output.outputStream(), password?.toCharArray()).use { zos ->
            entries.forEach { writeZipSource(zos, it.name, it, password != null, tracker) }
        }
    }
}
