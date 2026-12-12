package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.data.progress.IndeterminateProgressReporter
import com.todokanai.composepracticenew.data.progress.TransferTotal
import com.todokanai.composepracticenew.datasource.LocalFileChecks.checkDiskSpace
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * 아카이브 하나(단일 아카이브 또는 분할 압축 한 세트)의 항목을 푸는 일을 조율한다. 형식별 처리는 주입된 [ArchiveExtractor] 집합에 위임한다.
 * 지원 형식: ZIP·RAR(RAR4·RAR5)·7z·ISO(ISO9660·UDF). 그 밖은 범위 밖이다(예: TAR·GZIP).
 * 저장소 계약은 아카이브 하나만 받는다 — 여러 아카이브를 한 번에 푸는 것은 지원 범위 밖이다(#429).
 * @param extractors 형식별 아카이브 추출기 집합 — 각 nameRoleOf()가 역할을 주는 이름은 서로 배타적이다
 * @param leftovers 취소로 멈춘 항목의 쓰다 만 파일을 지우고, 지우지 못하면 알리는 LeftoverDiscarder
 */
class LocalArchiveExtraction @Inject constructor(
    private val extractors: Set<@JvmSuppressWildcards ArchiveExtractor>,
    private val leftovers: LeftoverDiscarder
) {

    suspend fun unzip(
        zipFiles: Set<String>,
        destPath: String,
        layout: ExtractLayout,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        // 추출 라이브러리의 콜백은 일시 중단할 수 없으므로 그 자리에서 답을 기다린다. 이 작업의 Job을 부모로 두어 작업 취소가 기다림을 끝낸다
        val job = coroutineContext.job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        localIo {
            val archive = when (val grouping = groupIntoArchives(zipFiles)) {
                is ArchiveGrouping.Archive -> grouping.archive
                is ArchiveGrouping.NotOneArchive -> throw IllegalArgumentException("아카이브 하나로 묶이는 경로만 받는다: 아카이브 ${grouping.count}개")
                is ArchiveGrouping.Unextractable -> return@localIo IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(File(grouping.firstPath).name))
            }
            // 산정과 추출은 같은 비밀번호 세션을 쓴다 — 산정에서 확인한 비밀번호를 추출에서 다시 묻지 않도록
            val passwords = passwordSessionOf(File(archive.openPath).name, askPassword, job, IndeterminateProgressReporter(onProgress))
            val size = archive.extractor.measure(archive.openPath, passwords, ExtractionScope.Whole)
            // 크기를 모르는 항목은 공간 검사에 넣지 못한다 — 그 몫이 부족하면 쓰기 단계의 실패로 끝난다
            checkDiskSpace(size.knownBytes, File(destPath).freeSpace)?.let { return@localIo IoResult.ItemFailed(it) }
            val tracker = startedTrackerOf(size, onProgress)

            val root = rootOf(File(destPath), archive, layout)
            // 바로 풀기의 루트는 사용자가 고른 목적지 폴더라 확인하지 않는다(링크로 들어온 폴더일 수 있다). 아카이브 폴더는 새로 놓는 자리라 확인한다
            val slot = if (layout == ExtractLayout.IntoDestination) WriteSlot.Ready(Unit) else mergeDirectoryResolving(root, ask)
            if (slot !is WriteSlot.Ready) {
                tracker.reportComplete()
                return@localIo if (slot == WriteSlot.Link) IoResult.PartiallyFailed(listOf(FailedItem(root.name, FailureReason.UnsupportedLink()))) else IoResult.Done
            }
            val failures = extractInto(root, archive.openPath, archive.extractor, passwords, tracker, ExtractionScope.Whole, ask)
                .map { if (layout == ExtractLayout.IntoDestination) it else it.under(root.name) }
            if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
        }
    }

    /** 고른 키는 내용 보기가 읽은 목록의 순번이라 풀기 전에 지금 목록의 식별값([listingIdOf])과 비교한다. 비교한 뒤 크기 계산·풀기가 압축 파일을 다시 여는 사이에 파일이 바뀌는 경우는 범위 밖이다. solid 압축은 고르지 않은 항목도 풀며 지나가므로 그 항목의 오류로 실패할 수 있다(실패는 그 항목의 아카이브 안 경로를 가리킨다). */
    suspend fun extractEntries(
        selection: ArchiveEntrySelection,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: (ProgressPhase) -> Unit
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        // unzip과 같은 이유로 작업의 Job을 부모로 답을 기다린다
        val job = coroutineContext.job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        localIo {
            val name = File(selection.archivePath).name
            val extractor = extractors.matchOf(name)?.takeIf { it.role is ArchiveNameRole.Entry }?.extractor
                ?: return@localIo IoResult.ItemFailed(FailureReason.UnsupportedArchiveFormat(name))
            val passwords = passwordSessionOf(name, askPassword, job, IndeterminateProgressReporter(onProgress))
            val entries = extractor.entries(selection.archivePath, passwords)
            if (listingIdOf(entries) != selection.listing) return@localIo IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed(name))
            val scope = ExtractionScope.Selected(selectedEntryPathsOf(entries, selection.folderNames, selection.keys))
            val dest = File(destPath)
            val size = extractor.measure(selection.archivePath, passwords, scope)
            // 크기를 모르는 항목은 공간 검사에 넣지 못한다(unzip과 같다)
            checkDiskSpace(size.knownBytes, dest.freeSpace)?.let { return@localIo IoResult.ItemFailed(it) }
            val tracker = startedTrackerOf(size, onProgress)
            // 루트는 사용자가 고른 목적지 폴더라 확인하지 않는다(바로 풀기와 같다)
            val failures = extractInto(dest, selection.archivePath, extractor, passwords, tracker, scope, ask)
            if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
        }
    }

    private fun startedTrackerOf(size: ArchiveSize, onProgress: (ProgressPhase) -> Unit): ByteProgressTracker =
        ByteProgressTracker(TransferTotal.of(size.knownBytes, size.unknownSizeCount), size.fileCount, onProgress).also { it.reportStart() }

    private fun extractInto(
        root: File,
        archivePath: String,
        extractor: ArchiveExtractor,
        passwords: ArchivePasswordSession,
        tracker: ByteProgressTracker,
        scope: ExtractionScope,
        ask: (WriteConflict) -> ConflictChoice
    ): List<FailedItem> {
        val writer = ArchiveEntryWriter(ExtractionRoot(root), ask, tracker, leftovers)
        extractor.extract(archivePath, writer, passwords, tracker, scope)
        tracker.reportComplete()
        return writer.failures
    }

    private fun passwordSessionOf(archiveName: String, askPassword: ArchivePasswordProvider, job: Job, checking: IndeterminateProgressReporter) =
        askingPasswordSession(archiveName, askPassword, job) { checking.report { IndeterminatePhase.CheckingPassword(archiveName) } }

    private fun rootOf(dest: File, archive: TargetArchive, layout: ExtractLayout): File = when (layout) {
        ExtractLayout.IntoArchiveFolder -> File(dest, archive.folderName)
        ExtractLayout.IntoDestination -> dest
    }

    fun extractionTargetOf(paths: Set<String>): String? =
        (groupIntoArchives(paths) as? ArchiveGrouping.Archive)?.archive?.openPath

    private fun groupIntoArchives(paths: Collection<String>): ArchiveGrouping {
        val named = paths.map { path -> namedPathOf(path) ?: return ArchiveGrouping.Unextractable(path) }
        val entrySets = named.filter { it.role is ArchiveNameRole.Entry }.mapTo(HashSet()) { it.setKey }
        named.firstOrNull { it.role is ArchiveNameRole.LaterVolume && it.setKey !in entrySets }?.let { return ArchiveGrouping.Unextractable(it.path) }
        val archives = named.filter { it.role is ArchiveNameRole.Entry }.map { TargetArchive(it.path, it.extractor, it.role.set.folderName) }
        return archives.singleOrNull()?.let(ArchiveGrouping::Archive) ?: ArchiveGrouping.NotOneArchive(archives.size)
    }

    private fun namedPathOf(path: String): NamedPath? =
        extractors.matchOf(File(path).name)?.let { NamedPath(path, it.extractor, it.role) }

    private data class NamedPath(val path: String, val extractor: ArchiveExtractor, val role: ArchiveNameRole) {
        val setKey: Triple<ArchiveExtractor, String?, String> get() = Triple(extractor, File(path).parent, role.set.id)
    }

    private data class TargetArchive(val openPath: String, val extractor: ArchiveExtractor, val folderName: String)

    private sealed interface ArchiveGrouping {

        data class Archive(val archive: TargetArchive) : ArchiveGrouping

        data class NotOneArchive(val count: Int) : ArchiveGrouping

        data class Unextractable(val firstPath: String) : ArchiveGrouping
    }
}
