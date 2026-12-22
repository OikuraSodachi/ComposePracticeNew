package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import java.io.File
import javax.inject.Inject

class ZipArchiveCompressor @Inject constructor() : ArchiveCompressor {

    override fun write(entries: List<ArchiveSource>, output: File, password: String?, tracker: ByteProgressTracker) {
        ZipOutputStream(output.outputStream(), password?.toCharArray()).use { zos ->
            entries.forEach { writeZipSource(zos, it.name, it, password != null, tracker) }
        }
    }
}
