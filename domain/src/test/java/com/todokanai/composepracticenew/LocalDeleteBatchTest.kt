package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalDeleteBatchTest {

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

    private val fileActionRepo = RecordingDeleteRepository()

    private val local = LocalFileOperationUseCase(
        FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, RecordingOperationNotices(), GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope),
        RecordingOperationNotices(),
        fileActionRepo,
        FileNameUseCase(NoStorageNameRules),
        LocalPathRules()
    )

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `여러 대상을 지우면 저장소를 한 번만 부르고 모든 대상을 함께 넘긴다`() {
        local.delete(linkedSetOf("/d/a", "/d/b.txt", "/d/c")) {}

        assertEquals(listOf(setOf("/d/a", "/d/b.txt", "/d/c")), fileActionRepo.deleteCalls)
    }

    private class RecordingDeleteRepository : FileActionRepository by UnexpectedFileActions {
        val deleteCalls = mutableListOf<Set<String>>()
        override suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener) = IoResult.Done.also { deleteCalls += targetFiles }
    }
}
