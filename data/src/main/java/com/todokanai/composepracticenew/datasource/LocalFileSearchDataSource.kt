package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.SearchQuery
import com.todokanai.composepracticenew.model.failedItemsAt
import com.todokanai.composepracticenew.data.FileEntry
import kotlinx.coroutines.Dispatchers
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

/**
 * 링크는 따라가지 않는다(walkFileTree 기본값) — 링크가 가리키는 폴더 안은 훑지 않아 순환이 생기지 않으며, 링크 자신은 이름이 맞으면 결과에 든다.
 */
@Singleton
class LocalFileSearchDataSource @Inject constructor(
    private val localFiles: LocalFileDataSource
) {

    fun search(roots: List<String>, query: SearchQuery): Flow<LocalSearchBatch> = channelFlow {
        // 버퍼가 무제한이라 trySend는 채널이 닫혔을 때(수집 취소)만 실패한다 — 그때는 다음 방문의 취소 확인이 훑기를 멈춘다
        val reporter = SearchReporter(REPORT_INTERVAL_NANOS, System::nanoTime) { trySend(it) }
        val job = coroutineContext.job
        roots.forEach { root -> searchRoot(Paths.get(root), query, job, reporter) }
        reporter.flush()
    }
        .buffer(Channel.UNLIMITED)
        .flowOn(Dispatchers.IO)

    private fun searchRoot(root: Path, query: SearchQuery, job: Job, reporter: SearchReporter) {
        val walked = localIo {
            val walkRoot = walkRootOf(root)
            Files.walkFileTree(walkRoot, SearchVisitor(walkRoot, query, job, { path, attrs -> localFiles.entryOf(path.toFile(), attrs) }, reporter))
            IoResult.Done
        }
        if (walked is IoResult.Failure) walked.failedItemsAt(root.toString()).forEach(reporter::unreadable)
    }

    /** walkFileTree는 이 방문자가 IOException을 던지지 않는 한 실패를 [visitFileFailed]·[postVisitDirectory]로만 알린다. 테스트에서 검증할 수 있도록 internal로 둔다. */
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
            // 열지 못한 폴더도 이름은 알 수 있다 — 이름이 맞으면 결과에 넣고, 그 아래는 훑지 못했음을 함께 알린다
            if (file != root) check(file, null)
            reporter.unreadable(FailedItem(file.toString(), ioFailureReasonOf(exc)))
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            // 디렉터리를 끝까지 나열하지 못했다 — 이미 찾은 항목은 남기고 이 디렉터리를 읽지 못한 항목으로 둔다
            if (exc != null) reporter.unreadable(FailedItem(dir.toString(), ioFailureReasonOf(exc)))
            return FileVisitResult.CONTINUE
        }

        private fun check(path: Path, attrs: BasicFileAttributes?) {
            val name = path.fileName?.toString() ?: return
            if (query.matches(name)) reporter.found(entryOf(path, attrs))
        }
    }

    /**
     * 항목마다 보내면 받는 쪽이 결과 목록을 항목 수만큼 다시 만들게 되므로, 보내는 횟수를 검색 시간에 비례하게 묶는다. 테스트에서 검증할 수 있도록 internal로 둔다.
     */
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
        /** 검색 결과 묶음을 보내는 최소 간격 — 결과가 화면에 늦지 않게 보이면서 목록을 지나치게 자주 다시 만들지 않는 값 */
        const val REPORT_INTERVAL_NANOS = 200_000_000L
    }
}

data class LocalSearchBatch(val found: List<FileEntry>, val unreadable: List<FailedItem>)
