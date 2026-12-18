package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.LocalTransferMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.usecase.ArchiveCopyUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase

class LocalTransferExecutor(
    private val remoteFileOperationUseCase: RemoteFileOperationUseCase,
    private val archiveCopyUseCase: ArchiveCopyUseCase,
    private val refreshLocal: suspend () -> Unit,
) {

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
