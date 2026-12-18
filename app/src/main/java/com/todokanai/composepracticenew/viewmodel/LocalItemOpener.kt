package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.tools.PendingRequest
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.OpenFileUseCase
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class LocalItemOpener @Inject constructor(
    private val openFileUseCase: OpenFileUseCase,
    private val archiveViewUseCase: ArchiveViewUseCase,
) {
    private val pendingArchiveView = PendingRequest<String>()

    val archiveViewRequest: StateFlow<String?> = pendingArchiveView.request

    fun onArchiveViewHandled(path: String) = pendingArchiveView.consume(path)

    suspend fun open(item: FileHolderItem) {
        val domain = item.toDomain()
        if (archiveViewUseCase.canView(domain)) pendingArchiveView.post(item.path)
        else openFileUseCase.open(domain)
    }
}
