package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class RenameOverwriteTest {

    private val scope = CoroutineScope(Job())

    private val notices = RecordingOperationNotices()
    private val orchestrator = FileOperationOrchestrator(NoOpNotifier, NoOpProgressReporter, notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, scope)
    private val local = LocalFileOperationUseCase(orchestrator, notices, UnexpectedFileActions, FileNameUseCase(NoStorageNameRules), LocalPathRules())
    private val remote = RemoteFileOperationUseCase(orchestrator, notices, UnexpectedRemoteTransfers, UnexpectedRemoteMutations, ConnectedSessionProvider, FileNameUseCase(NoStorageNameRules))

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `로컬 파일은 기존 파일을 덮어쓴다`() {
        assertEquals(RenameOverwrite.REPLACE_FILE, local.renameOverwriteOf(isDirectory = false))
    }

    @Test
    fun `로컬 폴더는 두 폴더를 합친다`() {
        assertEquals(RenameOverwrite.MERGE_FOLDER, local.renameOverwriteOf(isDirectory = true))
    }

    @Test
    fun `원격은 파일과 폴더 모두 서버 동작에 따른다`() {
        assertEquals(RenameOverwrite.STORAGE_DEFINED, remote.renameOverwriteOf(isDirectory = false))
        assertEquals(RenameOverwrite.STORAGE_DEFINED, remote.renameOverwriteOf(isDirectory = true))
    }
}
