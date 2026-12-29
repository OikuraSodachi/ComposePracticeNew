package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.SearchQuery
import com.todokanai.composepracticenew.model.failedItemsAt
import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalFileSearchDataSource @Inject constructor(
    private val localFiles: LocalFileDataSource,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    fun search(roots: List<String>, query: SearchQuery): Flow<LocalSearchBatch> = channelFlow {
        val reporter = SearchReporter(REPORT_INTERVAL_NANOS, System::nanoTime) { trySend(it) }
        val job = coroutineContext.job
        roots.forEach { root -> searchRoot(Paths.get(root), query, job, reporter) }
        reporter.flush()
    }
        .buffer(Channel.UNLIMITED)
        .flowOn(ioDispatcher)

    private fun searchRoot(root: Path, query: SearchQuery, job: Job, reporter: SearchReporter) {
        val walked = localIo {
            val walkRoot = walkRootOf(root)
            Files.walkFileTree(walkRoot, SearchVisitor(walkRoot, query, job, { path, attrs -> localFiles.entryOf(path.toFile(), attrs) }, reporter))
            IoResult.Done
        }
        if (walked is IoResult.Failure) walked.failedItemsAt(root.toString()).forEach(reporter::unreadable)
    }

    internal class SearchVisitor(
        private val root: Path,
        private val query: SearchQuery,
        private val job: Job,
        private val entryOf: (Path, BasicFileAttributes?) -> FileEntry,
        private val reporter: SearchReporter
    ) : SimpleFileVisitor<Path>() {

        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
            job.ensureActive()
            if (dir != root) check(dir, attrs)
            reporter.reportIfDue()
            return FileVisitResult.CONTINUE
        }

        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            job.ensureActive()
            check(file, attrs)
            reporter.reportIfDue()
            return FileVisitResult.CONTINUE
        }

        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
            if (file != root) check(file, null)
            reporter.unreadable(FailedItem(file.toString(), ioFailureReasonOf(exc)))
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            if (exc != null) reporter.unreadable(FailedItem(dir.toString(), ioFailureReasonOf(exc)))
            return FileVisitResult.CONTINUE
        }

        private fun check(path: Path, attrs: BasicFileAttributes?) {
            val name = path.fileName?.toString() ?: return
            if (query.matches(name)) reporter.found(entryOf(path, attrs))
        }
    }

    internal class SearchReporter(
        private val intervalNanos: Long,
        private val nanoTime: () -> Long,
        private val report: (LocalSearchBatch) -> Unit
    ) {
        private val found = mutableListOf<FileEntry>()
        private val unreadable = mutableListOf<FailedItem>()
        private var lastReportNanos = nanoTime()

        fun found(entry: FileEntry) {
            found += entry
        }

        fun unreadable(item: FailedItem) {
            unreadable += item
        }

        fun reportIfDue() {
            if (nanoTime() - lastReportNanos >= intervalNanos) flush()
        }

        fun flush() {
            lastReportNanos = nanoTime()
            if (found.isEmpty() && unreadable.isEmpty()) return
            report(LocalSearchBatch(found.toList(), unreadable.toList()))
            found.clear()
            unreadable.clear()
        }
    }

    private companion object {
        const val REPORT_INTERVAL_NANOS = 200_000_000L
    }
}

data class LocalSearchBatch(val found: List<FileEntry>, val unreadable: List<FailedItem>)
