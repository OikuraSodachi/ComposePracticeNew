package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.FakeFileNavigator
import com.todokanai.composepracticenew.NoStorageNameRules
import com.todokanai.composepracticenew.UnexpectedFileActions
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase

internal fun zipOnlySelectionActionRules(
    orchestrator: FileOperationOrchestrator,
    notices: OperationNoticeReporter,
    folder: FileNavigatorUseCase,
) = LocalSelectionActionRules(
    LocalFileOperationUseCase(orchestrator, notices, ZipOnlyFileActions, FileNameUseCase(NoStorageNameRules), FakeFileNavigator()),
    folder,
)

private object ZipOnlyFileActions : FileActionRepository by UnexpectedFileActions {
    override fun extractionTargetOf(paths: Set<String>): String? = paths.singleOrNull()?.takeIf { it.endsWith(".zip") }
}
