package com.todokanai.composepracticenew.datasource

import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

internal fun forceToDisk(entry: File) {
    val mode = if (entry.isDirectory) StandardOpenOption.READ else StandardOpenOption.WRITE
    FileChannel.open(entry.toPath(), mode).use { it.force(true) }
}
