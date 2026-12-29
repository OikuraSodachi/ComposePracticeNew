package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.ArchiveExtractor
import com.todokanai.composepracticenew.datasource.ArchiveNameRole
import com.todokanai.composepracticenew.datasource.archiveTreeOf
import com.todokanai.composepracticenew.datasource.askingPasswordSession
import com.todokanai.composepracticenew.datasource.listingIdOf
import com.todokanai.composepracticenew.datasource.localIo
import com.todokanai.composepracticenew.datasource.matchOf
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.ArchiveContents
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class ArchiveContentRepositoryImpl @Inject constructor(
    private val extractors: Set<@JvmSuppressWildcards ArchiveExtractor>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ArchiveContentRepository {

    override fun canView(path: String): Boolean = extractors.matchOf(File(path).name)?.role is ArchiveNameRole.Entry

    override suspend fun contentsOf(archivePath: String, askPassword: ArchivePasswordProvider): IoResult<ArchiveContents> = withContext(ioDispatcher) {
        val name = File(archivePath).name
        val job = coroutineContext.job
        localIo {
            val match = extractors.matchOf(name)?.takeIf { it.role is ArchiveNameRole.Entry }
                ?: return@localIo IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(name))
            val passwords = askingPasswordSession(name, askPassword, job) { job.ensureActive() }
            val entries = match.extractor.entries(archivePath, passwords)
            job.ensureActive()
            IoResult.Success(ArchiveContents(archiveTreeOf(entries), listingIdOf(entries)))
        }
    }
}
