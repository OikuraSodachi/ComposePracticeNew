package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.FakeNavigator
import com.todokanai.composepracticenew.NoStorageNameRules
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.OperationNoticeReporter
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import java.lang.reflect.Proxy

internal fun zipOnlySelectionActionRules(
    orchestrator: FileOperationOrchestrator,
    notices: OperationNoticeReporter,
    folder: FileNavigatorUseCase,
) = LocalSelectionActionRules(
    LocalFileOperationUseCase(orchestrator, notices, zipOnlyFileActions(), FileNameUseCase(NoStorageNameRules), FakeNavigator()),
    folder,
)

private fun zipOnlyFileActions(): FileActionRepository =
    Proxy.newProxyInstance(FileActionRepository::class.java.classLoader, arrayOf(FileActionRepository::class.java)) { _, method, args ->
        if (method.name != "extractionTargetOf") throw AssertionError("선택 판정이 파일 작업을 불렀다: ${method.name}")
        @Suppress("UNCHECKED_CAST")
        (args[0] as Set<String>).singleOrNull()?.takeIf { it.endsWith(".zip") }
    } as FileActionRepository
