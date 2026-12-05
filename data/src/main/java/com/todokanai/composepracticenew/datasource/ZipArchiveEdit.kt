package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.valueOr
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ZIP 압축 파일 안의 기존 항목을 고친다. 지원 형식과 원본을 사본으로 교체하는 방식은 [ZipArchiveRewrite]를 따르고, 같은 압축 파일의 추가와 차례로 실행한다.
 * 압축된 내용은 zip4j가 그대로 옮기므로 비밀번호를 묻지 않는다. 고칠 항목과 덮어쓸 항목은 작업마다 계획([zipRenamePlanOf]·[zipDeletePlanOf]·[zipMovePlanOf])이 정한다.
 * 같은 이름의 항목을 묻는 고치기(이동)는 압축 파일에 추가와 같이 잠금 안에서 묻는다 — 뒤의 쓰기가 앞의 쓰기의 결과로 묻도록.
 * zip4j의 지우기·이름 바꾸기는 진행을 보고하지 않아, 사본을 만든 뒤에는 진행 표시가 멈추고 취소는 고치기가 끝난 뒤 듣는다.
 * 지우기·이름 바꾸기는 단계마다 압축 파일 전체를 다시 쓰고, 합치기는 합치며 지울 폴더 항목 가운데 가장 깊은 것까지의 깊이만큼 단계가 늘어나 이 시간도 그만큼 길어진다.
 * @param rewrite 압축 파일을 잠그고 사본으로 고쳐 교체하는 ZipArchiveRewrite
 */
@Singleton
class ZipArchiveEdit @Inject constructor(
    private val rewrite: ZipArchiveRewrite,
) {

    /**
     * [target] 항목의 이름을 [newName]으로 바꾼다. 규칙은 [com.todokanai.composepracticenew.repository.ArchiveEditRepository.rename]과 같다.
     * @param target 이름을 바꿀 항목
     * @param newName 새 이름
     * @param overwrite 같은 이름의 항목이 있을 때 덮어쓰거나 합치는지
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과
     */
    suspend fun rename(target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> =
        edit(target.archivePath, target.listing, onProgress) { entries, archiveName ->
            zipRenamePlanOf(entries, target.folderNames, target.key, newName, overwrite, archiveName)
        }

    /**
     * [selection]으로 고른 항목을 지운다. 규칙은 [com.todokanai.composepracticenew.repository.ArchiveEditRepository.delete]와 같다.
     * @param selection 지울 항목
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과
     */
    suspend fun delete(selection: ArchiveEntrySelection, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> =
        edit(selection.archivePath, selection.listing, onProgress) { entries, archiveName ->
            zipDeletePlanOf(entries.map { it.info }, selection.folderNames, selection.keys, archiveName)
        }

    /**
     * [selection]으로 고른 항목을 [destination] 폴더로 옮긴다. 규칙은 [com.todokanai.composepracticenew.repository.ArchiveEditRepository.move]와 같다.
     * @param selection 옮길 항목
     * @param destination 옮겨 갈 폴더의 이름들(루트부터)
     * @param resolveConflict 같은 이름의 항목을 만났을 때 처리 방법을 묻는 통로
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과
     */
    suspend fun move(
        selection: ArchiveEntrySelection,
        destination: List<String>,
        resolveConflict: WriteConflictResolver,
        onProgress: (ProgressPhase) -> Unit,
    ): IoResult<Unit> {
        // 압축 파일에 추가와 같은 이유로 작업의 Job을 부모로 답을 기다린다 — 작업 취소가 기다림을 끝낸다
        val job = currentCoroutineContext().job
        val ask: (WriteConflict) -> ConflictChoice = { conflict -> runBlocking(job) { resolveConflict.resolve(conflict) } }
        return edit(selection.archivePath, selection.listing, onProgress) { entries, archiveName ->
            zipMovePlanOf(entries, selection.folderNames, selection.keys, destination, archiveName, ask)
        }
    }

    /**
     * [archivePath]의 압축 파일을 [planOf]가 정한 계획대로 고친다. 고칠 수 없는 형식이거나 목록이 [listing]과 다르면 바꾸지 않고 실패한다.
     * @param archivePath 고칠 ZIP의 경로
     * @param listing 고칠 항목을 고른 목록의 식별값
     * @param onProgress 진행 상태를 수신하는 콜백
     * @param planOf 압축 파일에 담긴 순서의 항목과 압축 파일 이름으로 고치기 계획을 정하는 함수
     * @return 결과
     */
    private suspend fun edit(
        archivePath: String,
        listing: ArchiveListingId,
        onProgress: (ProgressPhase) -> Unit,
        planOf: (entries: List<ZipRenameEntry>, archiveName: String) -> IoResult<ZipEditPlan>,
    ): IoResult<Unit> = withContext(Dispatchers.IO) {
        localIo {
            val archive = File(archivePath)
            if (!rewrite.canModify(archivePath)) return@localIo IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
            // 목록 확인부터 교체까지 잠금 안에서 한다 — 확인한 목록과 고치는 사본이 같은 압축 파일에서 나오도록
            rewrite.withLock(archive) { editLocked(archive, listing, onProgress, planOf) }
        }
    }

    /**
     * [archive]의 잠금을 쥔 채 [planOf]가 정한 계획대로 고친다.
     * @param archive 고칠 ZIP
     * @param listing 고칠 항목을 고른 목록의 식별값
     * @param onProgress 진행 상태를 수신하는 콜백
     * @param planOf 압축 파일에 담긴 순서의 항목과 압축 파일 이름으로 고치기 계획을 정하는 함수
     * @return 결과
     */
    private fun editLocked(
        archive: File,
        listing: ArchiveListingId,
        onProgress: (ProgressPhase) -> Unit,
        planOf: (entries: List<ZipRenameEntry>, archiveName: String) -> IoResult<ZipEditPlan>,
    ): IoResult<Unit> {
        val entries = rewrite.openOriginal(archive).use { zf ->
            zipHeadersOf(zf).map { ZipRenameEntry(zipEntryInfoOf(it), it.isFileNameUTF8Encoded) }
        }
        if (listingIdOf(entries.map { it.info }) != listing) return IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed(archive.name))
        val plan = planOf(entries, archive.name).valueOr { return it }
        if (plan.isEmpty) return IoResult.Done
        // zip4j의 지우기·이름 바꾸기는 각각 사본 옆에 새 파일을 다 쓴 뒤 사본과 바꾼다 — 사본과 그 새 파일이 함께 있는 동안이 가장 크다
        return rewrite.rewrite(archive, copies = 2, addedBytes = 0, addedFiles = 0, password = null, onProgress) { zf, _ ->
            plan.steps.forEach { step ->
                when (step) {
                    is ZipEditStep.Remove -> unwrappingZipTask { zf.removeFiles(step.names) }
                    is ZipEditStep.Rename -> unwrappingZipTask { zf.renameFiles(step.names) }
                }
            }
        }
    }
}
