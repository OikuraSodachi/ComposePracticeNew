package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.ProgressMark
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.failedItemsAt
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.operation.forEachCollectingFailures
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import javax.inject.Inject

/** 목적지가 원본 자신이거나 그 안쪽인지는 확인하지 않는다 — `LocalFileOperationUseCase`가 실행 전에 거부한다. 파티션 판별·여유 공간·장치 기록을 주입받는 것은 테스트가 Android 프레임워크와 폴더를 열 수 없는 OS(Windows) 없이 두 이동 경로·공간 부족·기록 순서를 재현하도록 하기 위해서다. */
class LocalTreeTransfer internal constructor(
    private val isSamePartition: (File, File) -> Boolean,
    private val freeSpaceOf: (File) -> Long,
    private val syncToDisk: (File) -> Unit,
    private val leftovers: LeftoverDiscarder
) {

    @Inject constructor(leftovers: LeftoverDiscarder) : this(LocalFileChecks::isSamePartition, File::getFreeSpace, ::forceToDisk, leftovers)

    suspend fun copy(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> = withContext(Dispatchers.IO) {
        localIo copy@{
            val roots = targetFiles.map(::File)
            val totals = treeTotalsOf(roots)
            val totalBytes = roots.sumOf { totals.of(it).bytes }
            checkDiskSpace(totalBytes, freeSpaceOf(File(targetPath)))?.let { return@copy IoResult.ItemFailed(it) }
            val progress = TreeProgress(ByteProgressTracker(totalBytes, roots.sumOf { totals.of(it).fileCount }, onProgress), totals)
            progress.reportStart()

            forEachCollectingFailures(roots, nameOf = { it.name }) { root ->
                transferRoot(root) { failures -> copyEntry(root, File(targetPath, root.name), progress, resolveConflict, deleteSource = false, failures) }
            }.also { progress.reportComplete() }
        }
    }

    suspend fun move(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> = withContext(Dispatchers.IO) {
        localIo move@{
            val roots = targetFiles.map(::File)
            val destDir = File(targetPath)

            // 이동 전에 모든 트리를 미리 탐색해 크기를 확보 (rename 후에는 원본이 사라지므로)
            val totals = treeTotalsOf(roots)
            val samePartition = roots.map { isSamePartition(it, destDir) }

            val crossBytes = roots.indices
                .filter { !samePartition[it] }
                .sumOf { totals.of(roots[it]).bytes }
            if (crossBytes > 0) {
                val free = freeSpaceOf(destDir)
                if (free == 0L) return@move IoResult.ItemFailed(FailureReason.NoFreeSpace)
                checkDiskSpace(crossBytes, free)?.let { return@move IoResult.ItemFailed(it) }
            }
            val progress = TreeProgress(ByteProgressTracker(roots.sumOf { totals.of(it).bytes }, roots.sumOf { totals.of(it).fileCount }, onProgress), totals)
            progress.reportStart()

            forEachCollectingFailures(roots.zip(samePartition), nameOf = { (root, _) -> root.name }) { (root, samePartitionAsDest) ->
                val dest = File(targetPath, root.name)
                transferRoot(root) { failures ->
                    if (samePartitionAsDest) renameEntry(root, dest, progress, resolveConflict, failures)
                    else copyEntry(root, dest, progress, resolveConflict, deleteSource = true, failures)
                }
            }.also { progress.reportComplete() }
        }
    }

    private inline fun transferRoot(root: File, transfer: (MutableList<EntryFailure>) -> Unit): IoResult<Unit> {
        val failures = mutableListOf<EntryFailure>()
        transfer(failures)
        return if (failures.isEmpty()) IoResult.Done
        else IoResult.PartiallyFailed(failures.flatMap { it.failure.failedItemsAt(root.slashRelativePathOf(it.file)) })
    }

    /** 실패를 항목마다 결과로 바꾼다 — 한 항목의 실패가 형제 항목과 다른 선택 항목을 멈추지 않도록(#502, #504). 실패한 항목의 남은 몫은 건너뛴 항목처럼 처리한 것으로 센다 — 진행이 멈춰 있다가 끝에 뛰지 않도록. 실패하면 false — [src]가 원래 자리에 남으므로 그것을 품은 폴더를 지우지 않도록. */
    private inline fun attempting(src: File, progress: TreeProgress, failures: MutableList<EntryFailure>, step: () -> Boolean): Boolean {
        val mark = progress.mark()
        return localIo { IoResult.Success(step()) }.valueOr { failure ->
            failures += EntryFailure(src, failure)
            progress.passOverRest(src, mark)
            return false
        }
    }

    private suspend fun copyEntry(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        deleteSource: Boolean,
        failures: MutableList<EntryFailure>
    ): Boolean = attempting(src, progress, failures) { copyEntryOrThrow(src, target, progress, resolveConflict, deleteSource, failures) }

    private suspend fun copyEntryOrThrow(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        deleteSource: Boolean,
        failures: MutableList<EntryFailure>
    ): Boolean {
        when (src.entryKind) {
            LocalEntryKind.LINK -> return false.also { failures += unsupportedLink(src) }
            LocalEntryKind.DIRECTORY -> {
                when (val slot = createDirectoryResolving(target) { resolveConflict.resolve(it) }) {
                    is WriteSlot.Ready -> Unit
                    WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
                }
                // 안쪽 원본을 지우기 전에 이 폴더의 이름을 장치에 남긴다 — 남기지 않으면 안쪽 파일을 기록해도 찾아갈 길이 없다
                if (deleteSource) syncToDisk(target.parentFile!!)
                val complete = childrenOf(src).fold(true) { complete, child ->
                    copyEntry(child, File(target, child.name), progress, resolveConflict, deleteSource, failures) && complete
                }
                if (complete && deleteSource) Files.delete(src.toPath())
                return complete
            }
            LocalEntryKind.FILE -> Unit
        }
        // 원본을 먼저 연다 — 덮어쓰기는 출력을 열 때 기존 내용을 비우므로, 원본을 열지 못하면 대상에 손대기 전에 실패해야 한다
        src.inputStream().use { input ->
            val output = when (val slot = openNewFileResolving(target) { resolveConflict.resolve(it) }) {
                is WriteSlot.Ready -> slot.value
                WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
            }
            progress.startFile()
            leftovers.deletingOnCancel(target) {
                output.use { progress.pump(input, it, src) }
            }
        }
        // 기록을 마친 뒤에 끝난 파일로 센다 — 큰 파일을 기록하는 동안 진행 표시가 끝난 것처럼 보이지 않도록
        if (deleteSource) persistCopy(target)
        progress.onFileCompleted(src)
        if (deleteSource) Files.delete(src.toPath())
        return true
    }

    /**
     * 다 쓴 복사본 [copy]의 내용과 그 이름(부모 폴더)을 장치에 기록한다. 원본을 지우기 전에 부른다 —
     * 닫은 출력은 OS 캐시에만 있을 수 있어, 지운 직후 전원이 끊기거나 매체가 빠지면 원본과 복사본을 함께 잃는다(#430).
     * @param copy 다 쓴 복사본
     * @throws IOException 기록하지 못했을 때 — 원본을 지우지 않고 실패로 알린다
     */
    private fun persistCopy(copy: File) {
        syncToDisk(copy)
        syncToDisk(copy.parentFile!!)
    }

    /** 폴더를 통째로 rename할 때는 안쪽을 훑지 않으므로 안쪽 링크도 링크 그대로 함께 옮겨진다 — 링크 자신을 옮길 뿐 따라가지 않는다. */
    private suspend fun renameEntry(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        failures: MutableList<EntryFailure>
    ): Boolean = attempting(src, progress, failures) { renameEntryOrThrow(src, target, progress, resolveConflict, failures) }

    private suspend fun renameEntryOrThrow(
        src: File,
        target: File,
        progress: TreeProgress,
        resolveConflict: WriteConflictResolver,
        failures: MutableList<EntryFailure>
    ): Boolean {
        val kind = src.entryKind
        if (kind == LocalEntryKind.LINK) return false.also { failures += unsupportedLink(src) }
        if (kind == LocalEntryKind.DIRECTORY) {
            try {
                // 덮어쓰지 않는 rename — 확인 뒤에 같은 이름의 빈 폴더가 생겼으면 그 빈 폴더를 대신하고, 비어 있지 않은 폴더나 파일이면 실패한다
                Files.move(src.toPath(), target.toPath())
                // 옮긴 트리를 작업 전에 센 몫으로 넘긴다 — 합치기로 내려가는 경로는 안쪽 항목이 스스로 센다
                progress.passOver(src)
                return true
            } catch (e: FileAlreadyExistsException) {
                when (val slot = resolveExisting(target, sourceIsDirectory = true) { resolveConflict.resolve(it) }) {
                    is WriteSlot.Ready -> Unit
                    WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
                }
            }
            val complete = childrenOf(src).fold(true) { complete, child ->
                renameEntry(child, File(target, child.name), progress, resolveConflict, failures) && complete
            }
            if (complete) Files.delete(src.toPath())
            return complete
        }
        // 파일의 rename은 같은 이름의 파일을 말없이 대신하므로(POSIX rename), 먼저 "없을 때만 만들기"로 자리를 확보한 뒤 그 자리를 대신한다
        when (val slot = reserveFileResolving(target) { resolveConflict.resolve(it) }) {
            // 확보한 자리를 rename으로 한 번에 대신한다 — 옮기지 못하면 이 이동이 만든 빈 파일만 지운다
            is WriteSlot.Ready -> try {
                replaceFileAtomically(src, target)
            } catch (e: IOException) {
                if (slot.value != FileReservation.CREATED) throw e
                return abandonedReservation(src, target, e, progress, failures)
            }
            WriteSlot.Skipped, WriteSlot.Link -> return passedOver(src, slot, progress, failures)
        }
        progress.passOver(src)
        return true
    }

    /**
     * 빈 파일을 지우지 못하면 그 사실을 [src]의 실패 원인에 담는다 — 빈 파일이 옮긴 파일처럼 남지 않도록(#431).
     */
    private fun abandonedReservation(src: File, reservation: File, error: IOException, progress: TreeProgress, failures: MutableList<EntryFailure>): Boolean {
        failures += EntryFailure(src, leftovers.discardInto(reservation, IoResult.ItemFailed(ioFailureReasonOf(error))))
        progress.passOver(src)
        return false
    }

    private fun passedOver(src: File, slot: WriteSlot<*>, progress: TreeProgress, failures: MutableList<EntryFailure>): Boolean {
        progress.passOver(src)
        if (slot == WriteSlot.Link) failures += unsupportedLink(src)
        return false
    }

    private fun unsupportedLink(src: File) = EntryFailure(src, IoResult.ItemFailed(FailureReason.UnsupportedLink()))

    /**
     * 폴더 [dir] 바로 아래 항목을 돌려준다.
     * @throws LocalFailureException 목록을 읽지 못했을 때([FailureReason.FolderUnreadable]) — 읽지 못한 폴더를 빈 폴더로 보고 지우지 않도록
     */
    private fun childrenOf(dir: File): List<File> = dir.listFiles()?.toList() ?: throw LocalFailureException(FailureReason.FolderUnreadable())

    /** 링크는 옮기지 않으므로 세지 않는다. 나열하지 못한 폴더의 안쪽은 순회에 나오지 않으므로 세지 못한다. */
    private fun treeTotalsOf(roots: List<File>): TreeTotals {
        val byEntry = HashMap<File, TreeTotal>()
        for (root in roots) for (entry in root.localTreeTopDown()) {
            when (entry.kind) {
                LocalTreeEntryKind.LINK -> Unit
                LocalTreeEntryKind.DIRECTORY, LocalTreeEntryKind.UNLISTED_DIRECTORY -> byEntry[entry.file] = TreeTotal.NONE
                LocalTreeEntryKind.FILE -> {
                    val file = TreeTotal(1, entry.file.length())
                    byEntry[entry.file] = file
                    // 선택 항목까지의 상위 폴더마다 이 파일의 몫을 더한다 — 위에서 아래로 훑으므로 상위 폴더는 이미 들어 있다
                    generateSequence(entry.file) { if (it == root) null else it.parentFile }.drop(1)
                        .forEach { dir -> byEntry[dir] = byEntry.getValue(dir) + file }
                }
            }
        }
        return TreeTotals(byEntry)
    }

    private class TreeTotal(val fileCount: Int, val bytes: Long) {
        operator fun plus(other: TreeTotal) = TreeTotal(fileCount + other.fileCount, bytes + other.bytes)

        companion object {
            val NONE = TreeTotal(0, 0L)
        }
    }

    /** 처리하는 동안 원본이 옮겨지거나 지워져 다시 훑을 수 없으므로, 처리하지 않은 항목의 몫은 작업 전에 센 이 값에서 찾는다. */
    private class TreeTotals(private val byEntry: Map<File, TreeTotal>) {
        fun of(entry: File): TreeTotal = byEntry[entry] ?: TreeTotal.NONE
    }

    /**
     * 작업 전체의 진행률과 작업 전에 센 항목별 몫. 바이트를 복사하지 않고 처리한 항목(rename·건너뛰기·실패)의 몫을 미리 센 값으로 넘긴다.
     * 복사한 바이트와 넘긴 몫이 같은 진행률에 쌓여야 기준점 뒤의 모자란 몫이 맞으므로, 진행 보고는 모두 이 클래스를 거친다.
     * @param totals 작업 전에 센 항목별 몫
     */
    private class TreeProgress(private val tracker: ByteProgressTracker, private val totals: TreeTotals) {
        fun reportStart() = tracker.reportStart()

        fun reportComplete() = tracker.reportComplete()

        fun mark(): ProgressMark = tracker.mark()

        fun startFile() = tracker.startFile()

        fun pump(input: InputStream, output: OutputStream, src: File) = tracker.pump(input, output, src.name, src.length())

        fun onFileCompleted(src: File) = tracker.onFileCompleted(src.name, src.length())

        fun passOver(src: File) = passOverRest(src, tracker.mark())

        /**
         * [mark] 뒤로 [src]에서 센 몫을 뺀 나머지를 처리한 것으로 넘긴다 — 도중에 실패한 항목의 남은 몫이 진행에서 빠지지 않도록.
         * @param mark [src]를 처리하기 전에 받은 기준점
         */
        fun passOverRest(src: File, mark: ProgressMark) {
            val total = totals.of(src)
            tracker.catchUp(mark, total.fileCount, total.bytes, src.name)
        }
    }
}

private class EntryFailure(val file: File, val failure: IoResult.Failure)
