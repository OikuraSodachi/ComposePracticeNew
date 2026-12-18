package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.service.FileOperationServicePolicy
import com.todokanai.composepracticenew.usecase.ProgressUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FileOperationServicePolicyTest {

    private val progressRepo = MutableProgressRepository()

    private val policy = FileOperationServicePolicy(ProgressUseCase(progressRepo))

    @Test
    fun `작업이 남아 있는 동안은 멈추지 않고 모두 끝나면 멈춘다`() = runTest(UnconfinedTestDispatcher()) {
        progressRepo.setProgressState(1, copying())
        progressRepo.setProgressState(2, copying())
        val stop = launch { policy.awaitStop() }

        progressRepo.removeProgress(1)
        assertFalse(stop.isCompleted)

        progressRepo.removeProgress(2)
        assertTrue(stop.isCompleted)
    }

    @Test
    fun `서비스가 시작되기 전에 작업이 끝났으면 바로 멈춘다`() = runTest(UnconfinedTestDispatcher()) {
        val stop = launch { policy.awaitStop() }

        assertTrue(stop.isCompleted)
    }

    private fun copying() = ProgressState(FileOperationType.COPY, ProgressPhase.Starting)
}
