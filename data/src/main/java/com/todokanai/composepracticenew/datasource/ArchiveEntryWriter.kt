package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.WriteConflict
import java.io.File
import java.io.OutputStream
import java.nio.file.Files

/** 형식과 무관한 규칙을 한 곳에 두어 [ArchiveExtractor] 구현체마다 같은 항목을 다르게 다루지 않도록 한다. 쓰지 않은 파일 항목은 진행률에서 처리한 것으로 넘긴다 — 진행률이 멈춰 있다가 완료 때 건너뛰지 않도록. @param ask 추출 라이브러리의 콜백 안에서 부르므로 일시 중단하지 않고 답을 기다린다 */
class ArchiveEntryWriter(
    private val root: ExtractionRoot,
    private val ask: (WriteConflict) -> ConflictChoice,
    private val tracker: ByteProgressTracker,
    private val leftovers: LeftoverDiscarder,
) {

    val failures: List<FailedItem>
        get() = failureList

    private val failureList = mutableListOf<FailedItem>()

    private val skippedFolders = mutableSetOf<File>()

    fun createFolder(entryName: String) {
        targetOrSkip(entryName)?.let(::folderReady)
    }

    fun openFile(entryName: String, fileBytes: Long?): OutputStream? =
        openOrSkip(entryName) ?: null.also { passOver(entryName, fileBytes) }

    /** 링크는 지원 범위 밖이다 — 링크 대상 경로를 내용으로 한 파일이나 빈 파일을 성공으로 남기지 않도록 만들지 않는다(#424). */
    fun skipLink(entryName: String, fileBytes: Long?) {
        failureList += FailedItem(entryName, FailureReason.UnsupportedLink())
        passOver(entryName, fileBytes)
    }

    private fun openOrSkip(entryName: String): OutputStream? {
        val target = targetOrSkip(entryName) ?: return null
        val parent = target.parentFile ?: return null
        if (!folderReady(parent)) return null
        return when (val slot = openNewFileResolving(target, ask)) {
            is WriteSlot.Ready -> slot.value
            WriteSlot.Skipped -> null
            WriteSlot.Link -> null.also { failureList += linkFailureAt(target) }
        }
    }

    /** 쓰다 만 파일이 온전한 파일처럼 남지 않도록 지운다(#431). 그 항목의 출력 스트림을 닫은 뒤에 부른다. */
    fun discardFile(entryName: String) {
        root.targetOf(entryName)?.let(leftovers::discardReporting)
    }

    /** 루트는 [ExtractionRoot]가 링크를 푼 정규 경로이므로 링크로 보이지 않는다. */
    private fun folderReady(dir: File): Boolean {
        if (skippedFolders.any { dir.startsWith(it) }) return false
        return foldersFromRootTo(dir).all(::createdFolder)
    }

    private fun createdFolder(folder: File): Boolean {
        if (folder.entryKind == LocalEntryKind.DIRECTORY) return true
        return when (mergeDirectoryResolving(folder, ask)) {
            is WriteSlot.Ready -> true
            WriteSlot.Skipped -> false.also { skippedFolders += folder }
            WriteSlot.Link -> false.also { skippedFolders += folder; failureList += linkFailureAt(folder) }
        }
    }

    private fun linkFailureAt(target: File): FailedItem = FailedItem(root.directory.slashRelativePathOf(target), FailureReason.UnsupportedLink())

    private fun foldersFromRootTo(dir: File): List<File> =
        generateSequence(dir) { if (it == root.directory) null else it.parentFile }.toList().asReversed()

    private fun targetOrSkip(entryName: String): File? =
        root.targetOf(entryName) ?: null.also { failureList += FailedItem(entryName, FailureReason.UnsafeArchiveEntryPath) }

    private fun passOver(entryName: String, fileBytes: Long?) {
        tracker.skipFiles(1)
        fileBytes?.let { tracker.addBytes(it, entryName, fileBytes = null) }
    }
}

/**
 * [dir]과 그 부모 디렉터리를 만든다. 만들지 못하면 false만 돌려주는 [File.mkdirs]와 달리 실패를 IOException으로 알린다.
 * @param dir 만들 디렉터리
 * @throws java.io.IOException 디렉터리를 만들지 못했을 때(같은 이름의 파일이 있는 경우 포함)
 */
internal fun createDirectories(dir: File) {
    Files.createDirectories(dir.toPath())
}
