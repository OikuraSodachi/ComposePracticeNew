package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File

interface ArchiveCompressor {

    fun refusalOf(source: ArchiveSource): FailureReason?

    fun write(entries: List<ArchiveSource>, output: File, password: ArchivePassword?, tracker: ByteProgressTracker)
}

sealed interface ArchiveSource {

    val name: String

    data class Folder(override val name: String) : ArchiveSource

    data class Regular(override val name: String, val file: File, val bytes: Long) : ArchiveSource
}
