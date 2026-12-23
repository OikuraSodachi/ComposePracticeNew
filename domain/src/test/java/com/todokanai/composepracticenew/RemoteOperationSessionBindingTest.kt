package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.operation.FileOperationNotifier
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.operation.OperationProtection
import com.todokanai.composepracticenew.repository.ProgressListener
import com.todokanai.composepracticenew.repository.ProgressReporter
import com.todokanai.composepracticenew.repository.RemoteFileMutationRepository
import com.todokanai.composepracticenew.repository.RemoteFileTransferRepository
import com.todokanai.composepracticenew.repository.RemoteSessionProvider
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.RemoteFileOperationUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteOperationSessionBindingTest {

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
    private val notices = RecordingOperationNotices()
    private val sessions = SwitchableSessions()
    private val protectionGate = CompletableDeferred<Unit>()
    private val transferRepo = SessionRecordingTransfers()
    private val mutationRepo = SessionRecordingMutations()
    private val orchestrator = FileOperationOrchestrator(NoOpNotifier, NoOpProgress, notices, GatedProtection(protectionGate), UnexpectedQuestions, NoOpFailureRecorder, scope)
    private val remote = RemoteFileOperationUseCase(orchestrator, notices, transferRepo, mutationRepo, sessions, FileNameUseCase(NoStorageNameRules))

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `보호를 기다리는 동안 다른 서버에 접속해도 업로드는 요청할 때의 세션으로 실행한다`() {
        sessions.current = FIRST

        remote.upload(listOf(item("/local/a.txt")), "ftp://h/r") {}
        sessions.current = SECOND
        protectionGate.complete(Unit)

        assertEquals(listOf(FIRST.id), transferRepo.sessionIds)
    }

    @Test
    fun `다운로드·삭제·이름 변경·새 폴더도 요청할 때의 세션으로 실행한다`() {
        sessions.current = FIRST

        remote.download(listOf(item("ftp://h/r/a.txt")), "/local") {}
        remote.deleteRemote(listOf(item("ftp://h/r/b.txt"))) {}
        remote.renameRemote("ftp://h/r/c.txt", "d.txt") {}
        remote.makeDirectoryRemote("ftp://h/r", "new") {}
        sessions.current = SECOND
        protectionGate.complete(Unit)

        assertEquals(listOf(FIRST.id), transferRepo.sessionIds)
        assertEquals(listOf(FIRST.id, FIRST.id, FIRST.id), mutationRepo.sessionIds)
    }

    @Test
    fun `요청할 때 연결돼 있지 않으면 저장소를 부르지 않고 연결 없음으로 알린다`() {
        sessions.current = null

        remote.upload(listOf(item("/local/a.txt")), "ftp://h/r") {}
        sessions.current = FIRST
        protectionGate.complete(Unit)

        assertTrue(transferRepo.sessionIds.isEmpty())
        assertEquals(listOf(NoticeMessage.OperationFailed(OperationKind.Tracked(FileOperationType.UPLOAD), IoResult.ConnectionLost(FailureReason.NotConnected))), notices.failures)
    }

    private fun item(path: String) =
        FileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast('/'), sizeBytes = null, lastModifiedMillis = 0L)

    private class SwitchableSessions : RemoteSessionProvider {
        var current: RemoteSession? = null
        override fun current(): RemoteSession? = current
    }

    private class GatedProtection(private val gate: CompletableDeferred<Unit>) : OperationProtection {
        override suspend fun acquire(): IoResult<Unit> {
            gate.await()
            return IoResult.Done
        }
    }

    private class SessionRecordingTransfers : RemoteFileTransferRepository {
        val sessionIds = mutableListOf<Long>()
        override suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener) =
            IoResult.Done.also { sessionIds += session.id }
        override suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener) =
            IoResult.Done.also { sessionIds += session.id }
    }

    private class SessionRecordingMutations : RemoteFileMutationRepository {
        val sessionIds = mutableListOf<Long>()
        override suspend fun rename(session: RemoteSession, path: String, newName: EntryName) = IoResult.Done.also { sessionIds += session.id }
        override suspend fun delete(session: RemoteSession, items: List<FileHolderItem>, onProgress: ProgressListener) = IoResult.Done.also { sessionIds += session.id }
        override suspend fun makeDirectory(session: RemoteSession, parentPath: String, name: EntryName) = IoResult.Done.also { sessionIds += session.id }
    }

    private object NoOpProgress : ProgressReporter {
        override fun setProgressState(instanceId: Int, state: ProgressState) {}
        override fun removeProgress(instanceId: Int) {}
    }

    private object NoOpNotifier : FileOperationNotifier {
        override fun progressNotification(state: ProgressState, instanceId: Int) {}
        override fun completedNotification(kind: OperationKind, instanceId: Int) {}
        override fun cancelNotification(instanceId: Int) {}
        override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
    }

    private companion object {
        val FIRST = RemoteSession(1, RemoteStorageItem(name = "first", address = "first", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")))
        val SECOND = RemoteSession(2, RemoteStorageItem(name = "second", address = "second", port = 21, userId = "u", password = "p", settings = RemoteProtocolSettings.Ftp("UTF-8")))
    }
}
