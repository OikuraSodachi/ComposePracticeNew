package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.SizeMeasurement
import com.todokanai.composepracticenew.model.failedItemsAt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.DirectoryStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject

class LocalFileInfoDataSource internal constructor(
    private val ioDispatcher: CoroutineDispatcher,
    private val openDirectory: (Path) -> DirectoryStream<Path>
) {

    @Inject constructor(@IoDispatcher ioDispatcher: CoroutineDispatcher) : this(ioDispatcher, { Files.newDirectoryStream(it) })

    suspend fun readAttributes(path: String): IoResult<ItemAttributes> = withContext(ioDispatcher) {
        localIo {
            val attrs = Files.readAttributes(Paths.get(path), BasicFileAttributes::class.java)
            IoResult.Success(ItemAttributes(isDirectory = attrs.isDirectory, lastModifiedMillis = attrs.lastModifiedTime().toMillis()))
        }
    }

    suspend fun measureSize(paths: List<String>): IoResult<SizeMeasurement> = withContext(ioDispatcher) {
        val visitor = SizeVisitor(coroutineContext.job)
        paths.forEach { measureRoot(Paths.get(it), visitor) }
        IoResult.Success(visitor.result())
    }

    suspend fun countChildren(path: String): IoResult<Int> = withContext(ioDispatcher) {
        localIo(describe = { listingFailureReasonOf(it) }) {
            IoResult.Success(readingDirectory({ openDirectory(Paths.get(path)) }) { entries -> entries.count() })
        }
    }

    private fun measureRoot(root: Path, visitor: SizeVisitor) {
        val walked = localIo {
            Files.walkFileTree(walkRootOf(root), visitor)
            IoResult.Done
        }
        if (walked is IoResult.Failure) walked.failedItemsAt(root.toString()).forEach(visitor::addUnreadable)
    }

    internal class SizeVisitor(private val job: Job) : SimpleFileVisitor<Path>() {
        private var bytes = 0L
        private val unreadable = mutableListOf<FailedItem>()

        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
            job.ensureActive()
            return FileVisitResult.CONTINUE
        }

        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            job.ensureActive()
            if (attrs.isRegularFile) bytes += attrs.size()
            return FileVisitResult.CONTINUE
        }

        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
            addUnreadable(FailedItem(file.toString(), ioFailureReasonOf(exc)))
            return FileVisitResult.CONTINUE
        }

        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
            if (exc != null) addUnreadable(FailedItem(dir.toString(), ioFailureReasonOf(exc)))
            return FileVisitResult.CONTINUE
        }

        fun addUnreadable(item: FailedItem) {
            unreadable += item
        }

        fun result(): SizeMeasurement =
            if (unreadable.isEmpty()) SizeMeasurement.Complete(bytes)
            else SizeMeasurement.LowerBound(bytes, unreadable.toList())
    }
}
