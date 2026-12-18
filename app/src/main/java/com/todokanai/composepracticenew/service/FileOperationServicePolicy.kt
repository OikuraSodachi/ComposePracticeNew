package com.todokanai.composepracticenew.service

import com.todokanai.composepracticenew.usecase.ProgressUseCase
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class FileOperationServicePolicy @Inject constructor(
    private val progressUseCase: ProgressUseCase
) {

    suspend fun awaitStop() {
        progressUseCase.progressMap.first { it.isEmpty() }
    }
}
