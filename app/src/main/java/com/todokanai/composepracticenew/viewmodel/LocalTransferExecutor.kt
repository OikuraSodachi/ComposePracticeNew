package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.LocalTransferMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.usecase.ArchiveCopyUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase

/**
 * 파일 전송 조율 ViewModel이 구성(composition)으로 보유한다 — 조율 ViewModel은 언제 실행할지(선택 상태)만 정하고, 무엇으로 실행할지는 여기서 정한다.
 */
class LocalTransferExecutor(
    private val remoteFileOperationUseCase: RemoteFileOperationUseCase,
    private val archiveCopyUseCase: ArchiveCopyUseCase,
    private val refreshLocal: suspend () -> Unit,
) {

    /**
     * 같은 이름의 로컬 파일은 작업이 그 항목을 쓰려 할 때 묻는다(전역 충돌 질문).
     */
    fun run(transfer: LocalTransferMode, destPath: String) {
        when (transfer) {
            is SelectMode.Download -> remoteFileOperationUseCase.download(
                items = transfer.pending.map { it.toDomain() },
                localDestPath = destPath,
                onRefresh = refreshLocal
            )
            is SelectMode.ArchiveCopy -> archiveCopyUseCase.copy(transfer.selection, destPath, onRefresh = refreshLocal)
        }
    }
}
