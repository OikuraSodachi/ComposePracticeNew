package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.valueOr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ZIP 압축 파일 안의 기존 항목을 고친다. 지원 형식과 원본을 사본으로 교체하는 방식은 [ZipArchiveRewrite]를 따르고, 같은 압축 파일의 추가와 차례로 실행한다.
 * 압축된 내용은 zip4j가 그대로 옮기므로 비밀번호를 묻지 않는다. 고칠 항목과 덮어쓸 항목은 [zipRenamePlanOf]가 정한다.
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
        withContext(Dispatchers.IO) {
            localIo {
                val archive = File(target.archivePath)
                if (!rewrite.canModify(target.archivePath)) return@localIo IoResult.ItemFailed(FailureReason.ArchiveNotModifiable(archive.name))
                // 목록 확인부터 교체까지 잠금 안에서 한다 — 확인한 목록과 고치는 사본이 같은 압축 파일에서 나오도록
                rewrite.withLock(archive) { renameLocked(archive, target, newName, overwrite, onProgress) }
            }
        }

    /**
     * [archive]의 잠금을 쥔 채 [target] 항목의 이름을 바꾼다.
     * @param archive 고칠 ZIP
     * @param target 이름을 바꿀 항목
     * @param newName 새 이름
     * @param overwrite 같은 이름의 항목이 있을 때 덮어쓰거나 합치는지
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과
     */
    private fun renameLocked(archive: File, target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onProgress: (ProgressPhase) -> Unit): IoResult<Unit> {
        val entries = rewrite.openOriginal(archive).use { zf ->
            zipHeadersOf(zf).map { ZipRenameEntry(zipEntryInfoOf(it), it.isFileNameUTF8Encoded) }
        }
        if (listingIdOf(entries.map { it.info }) != target.listing) return IoResult.ItemFailed(FailureReason.ArchiveChangedSinceViewed(archive.name))
        val plan = zipRenamePlanOf(entries, target.folderNames, target.key, newName, overwrite, archive.name).valueOr { return it }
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
