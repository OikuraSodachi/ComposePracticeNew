package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.SizeMeasurement
import com.todokanai.composepracticenew.model.failedItemsAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.NotDirectoryException
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject

/** 특수 파일(FIFO, 장치 파일, 소켓)은 디스크에 내용이 없어 0으로 친다 — stat이 보고하는 크기도 0이며, 읽지 못한 항목이 아니므로 하한으로 알리지 않는다. 트리 안의 링크는 따라가지 않는다 — 링크 대상은 이 폴더의 내용이 아니며, 따라가지 않으므로 링크 순환이 있어도 측정이 끝난다. */
class LocalFileInfoDataSource @Inject constructor() {

    /** 링크는 따라가 대상의 속성을 읽는다 — 크기 측정([measureSize])과 같은 대상을 보이도록. */
    suspend fun readAttributes(path: String): IoResult<ItemAttributes> = withContext(Dispatchers.IO) {
        localIo {
            val attrs = Files.readAttributes(Paths.get(path), BasicFileAttributes::class.java)
            IoResult.Success(ItemAttributes(isDirectory = attrs.isDirectory, lastModifiedMillis = attrs.lastModifiedTime().toMillis()))
        }
    }

    suspend fun measureSize(paths: List<String>): IoResult<SizeMeasurement> = withContext(Dispatchers.IO) {
        val visitor = SizeVisitor(coroutineContext.job)
        paths.forEach { measureRoot(Paths.get(it), visitor) }
        IoResult.Success(visitor.result())
    }

    suspend fun countChildren(path: String): IoResult<Int> = withContext(Dispatchers.IO) {
        localIo(describe = ::listFailureReason) {
            IoResult.Success(Files.newDirectoryStream(Paths.get(path)).use { entries -> entries.count() })
        }
    }

    /**
     * 디렉터리를 나열하지 못한 원인을 정한다. NIO 예외의 메시지는 경로뿐인 경우가 많아 예외 종류로 원인을 정한다.
     * @return 실패 원인. 나열 거부가 아닌 실패는 [ioFailureReasonOf]로 정한다
     */
    private fun listFailureReason(e: IOException): FailureReason? = when (e) {
        is NotDirectoryException -> FailureReason.FolderNotListed(ListingRefusal.NOT_FOLDER)
        is AccessDeniedException -> FailureReason.FolderNotListed(ListingRefusal.ACCESS_DENIED)
        is NoSuchFileException -> FailureReason.FolderNotListed(ListingRefusal.NOT_FOUND)
        else -> ioFailureReasonOf(e)
    }

    private fun measureRoot(root: Path, visitor: SizeVisitor) {
        val walked = localIo {
            Files.walkFileTree(walkRootOf(root), visitor)
            IoResult.Done
        }
        if (walked is IoResult.Failure) walked.failedItemsAt(root.toString()).forEach(visitor::addUnreadable)
    }

    /**
     * walkFileTree는 이 방문자가 IOException을 던지지 않는 한 실패를 [visitFileFailed]로만 알린다. 취소 확인을 테스트에서 검증할 수 있도록 internal로 둔다.
     */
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
            // 디렉터리를 끝까지 나열하지 못했다 — 이미 더한 항목은 남기고 이 디렉터리를 읽지 못한 항목으로 둔다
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
