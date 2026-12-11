package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.todokanai.composepracticenew.ExactNameMatching
import com.todokanai.composepracticenew.InMemorySortPreference
import com.todokanai.composepracticenew.TEST_LISTING
import com.todokanai.composepracticenew.FakeNavigator
import com.todokanai.composepracticenew.GrantedProtection
import com.todokanai.composepracticenew.NoOpFailureRecorder
import com.todokanai.composepracticenew.NoOpNotifier
import com.todokanai.composepracticenew.RecordingArchiveAddRepository
import com.todokanai.composepracticenew.RecordingArchiveEditRepository
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.RecordingProgressReporter
import com.todokanai.composepracticenew.UnexpectedQuestions
import com.todokanai.composepracticenew.ViewableArchives
import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.model.ArchiveListingId
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.model.RelocateOperation
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.model.SortMode
import com.todokanai.composepracticenew.repository.ArchiveModifiability
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRow
import com.todokanai.composepracticenew.ui.model.ArchiveEntryRowKind
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.SizeInfo
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.usecase.ArchiveAddUseCase
import com.todokanai.composepracticenew.usecase.ArchiveEditUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [ArchiveViewViewModel]이 압축 파일 목록을 한 번 읽어 정렬해 보이고, 폴더 안팎으로 오가며 루트에서 뒤로가면 화면을 닫고,
 * 읽기 실패를 빈 폴더가 아니라 실패로 보이며, 목록 암호화 압축 파일의 비밀번호를 묻고 취소하면 화면을 닫고,
 * 다중 선택 중에는 행을 누르면 폴더로 들어가지 않고 선택을 토글하며 뒤로가기가 선택만 비우는지 검증하는 단위 테스트.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArchiveViewViewModelTest {

    /** 압축 파일 저장소. 읽을 때마다 경로를 남긴다. */
    private val archives = ViewableArchives()
    private val sortPreference = InMemorySortPreference()
    /** 압축 파일에 추가 저장소. */
    private val archiveAdds = RecordingArchiveAddRepository()
    /** 압축 파일 안 항목 고치기 저장소. */
    private val archiveEdits = RecordingArchiveEditRepository()
    /** 바꿀 수 있는 형식 판정. `/s/a.zip`만 바꿀 수 있다. */
    private val modifiability = ArchiveModifiability { it == "/s/a.zip" }
    /** 작업 실행 스코프. 작업이 그 자리에서 끝나도록 Unconfined로 둔다. */
    private val operationScope = CoroutineScope(Job() + Dispatchers.Unconfined)
    /** 추가 뒤 다시 조회하는 로컬 탐색. */
    private val localNav = FakeNavigator()
    /** 실행 전 거부 알림. */
    private val notices = RecordingOperationNotices()
    private val orchestrator = FileOperationOrchestrator(NoOpNotifier, RecordingProgressReporter(), notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, operationScope)

    /** 루트에 파일 둘(b, a)과 폴더 하나(dir — 안에 in.txt)를 둔 트리. */
    private val tree = ArchiveFolder(listOf(
        ArchiveEntry.File("b.txt", 2, null, isEncrypted = false, ArchiveEntryKey.Item(0)),
        ArchiveEntry.Folder(
            "dir", null,
            ArchiveFolder(listOf(ArchiveEntry.File("in.txt", 1, null, isEncrypted = true, ArchiveEntryKey.Item(1)))),
            ArchiveEntryKey.Folder("dir")
        ),
        ArchiveEntry.File("a.txt", 1, null, isEncrypted = false, ArchiveEntryKey.Item(2)),
    ))
    /** 메인과 ViewModel에 주입하는 디스패처(정렬·크기 합 계산)를 함께 맡는 테스트 디스패처. 계산이 테스트 스레드에서 끝나 테스트가 끝난 뒤 메인으로 돌아오는 일이 없다. */
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        archives.contents = { IoResult.Success(tree) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `열면 목록을 읽어 정렬 기준대로 보인다`() {
        val viewModel = viewModel()

        assertEquals(listOf("dir", "a.txt", "b.txt"), loadedRows(viewModel).map { it.name })
        assertEquals(listOf("/s/a.zip"), archives.reads)
    }

    @Test
    fun `정렬 기준이 바뀌면 다시 읽지 않고 다시 정렬한다`() {
        val viewModel = viewModel()
        loadedRows(viewModel)

        sortPreference.saveSortBy(SortMode.BY_NAME_DESCENDING)

        awaitRows(viewModel) { rows -> rows.map { it.name } == listOf("dir", "b.txt", "a.txt") }
        assertEquals(1, archives.reads.size)
    }

    @Test
    fun `폴더 행을 누르면 들어가고 뒤로가면 나오며 루트에서 뒤로가면 화면을 닫는다`() {
        val viewModel = viewModel()
        val folder = loadedRows(viewModel).first { it.kind == ArchiveEntryRowKind.FOLDER }

        viewModel.onRowClick(folder)
        val inner = awaitRows(viewModel) { rows -> rows.singleOrNull()?.name == "in.txt" }
        assertEquals(ArchiveEntryRowKind.ENCRYPTED_FILE, inner.single().kind)
        assertEquals(listOf("dir"), viewModel.uiState.value.folderNames)

        var closed = false
        viewModel.onBackPressed { closed = true }
        assertEquals(listOf("dir", "a.txt", "b.txt"), awaitRows(viewModel) { rows -> rows.size == 3 }.map { it.name })
        assertFalse(closed)

        viewModel.onBackPressed { closed = true }
        assertTrue(closed)
    }

    @Test
    fun `파일 행을 누르면 아무것도 하지 않는다`() {
        val viewModel = viewModel()
        val file = loadedRows(viewModel).first { it.kind == ArchiveEntryRowKind.FILE }

        viewModel.onRowClick(file)

        assertEquals(emptyList<String>(), viewModel.uiState.value.folderNames)
    }

    @Test
    fun `다중 선택 중에는 폴더 행을 눌러도 들어가지 않고 선택을 토글한다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        val folder = rows.first { it.kind == ArchiveEntryRowKind.FOLDER }
        val file = rows.first { it.name == "a.txt" }

        viewModel.startMultiSelect(file)
        viewModel.onRowClick(folder)
        assertEquals(listOf("dir", "a.txt"), selectedNames(viewModel))
        assertEquals(emptyList<String>(), viewModel.uiState.value.folderNames)

        viewModel.onRowClick(file)
        assertEquals(listOf("dir"), selectedNames(viewModel))
    }

    @Test
    fun `선택은 이름이 아니라 키로 들어 이름이 같은 파일을 따로 고른다`() {
        archives.contents = { IoResult.Success(ArchiveFolder(listOf(
            ArchiveEntry.File("same.txt", 1, null, isEncrypted = false, ArchiveEntryKey.Item(0)),
            ArchiveEntry.File("same.txt", 2, null, isEncrypted = false, ArchiveEntryKey.Item(1)),
        ))) }
        val viewModel = viewModel()
        val second = loadedRows(viewModel).single { it.key == ArchiveEntryKey.Item(1) }

        viewModel.startMultiSelect(second)

        val selected = await(viewModel) { it.selection is ArchiveViewSelection.MultiSelect }.selection as ArchiveViewSelection.MultiSelect
        assertEquals(listOf(ArchiveEntryKey.Item(1)), selected.selected.map { it.key })
    }

    @Test
    fun `정렬이 바뀌어도 선택이 이어진다`() {
        val viewModel = viewModel()
        viewModel.startMultiSelect(loadedRows(viewModel).first { it.name == "a.txt" })

        sortPreference.saveSortBy(SortMode.BY_NAME_DESCENDING)

        awaitRows(viewModel) { rows -> rows.map { it.name } == listOf("dir", "b.txt", "a.txt") }
        assertEquals(listOf("a.txt"), selectedNames(viewModel))
    }

    @Test
    fun `모두 선택으로 비워도 다중 선택은 유지하고 뒤로가기는 선택만 비운다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows.first())

        viewModel.replaceSelection(emptyList())
        assertEquals(emptyList<String>(), selectedNames(viewModel))

        var closed = false
        viewModel.onBackPressed { closed = true }
        assertFalse(closed)
        assertEquals(ArchiveViewSelection.None, await(viewModel) { it.selection == ArchiveViewSelection.None }.selection)

        viewModel.replaceSelection(rows)
        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
    }

    @Test
    fun `복사로 꺼내면 지금 폴더와 고른 키와 목록 식별값을 담고 기본 모드로 돌아간다`() {
        val viewModel = viewModel()
        viewModel.onRowClick(loadedRows(viewModel).first { it.kind == ArchiveEntryRowKind.FOLDER })
        viewModel.startMultiSelect(awaitRows(viewModel) { rows -> rows.singleOrNull()?.name == "in.txt" }.single())

        val selection = viewModel.submitCopy()

        assertEquals(ArchiveEntrySelection("/s/a.zip", TEST_LISTING, listOf("dir"), setOf(ArchiveEntryKey.Item(1))), selection)
        assertEquals(ArchiveViewSelection.None, await(viewModel) { it.selection == ArchiveViewSelection.None }.selection)
    }

    @Test
    fun `다중 선택이 아니거나 비었으면 복사로 꺼내지 않고 선택을 그대로 둔다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        assertNull(viewModel.submitCopy())

        viewModel.startMultiSelect(rows.first())
        viewModel.replaceSelection(emptyList())

        assertNull(viewModel.submitCopy())
        assertTrue(viewModel.uiState.value.selection is ArchiveViewSelection.MultiSelect)
    }

    @Test
    fun `다시 읽으면 다중 선택을 끝낸다`() {
        val viewModel = viewModel()
        viewModel.startMultiSelect(loadedRows(viewModel).first())

        viewModel.retry()

        loadedRows(viewModel)
        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
    }

    @Test
    fun `읽지 못하면 빈 폴더가 아니라 실패를 보이고 다시 시도하면 다시 읽는다`() {
        archives.contents = { IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")) }
        val viewModel = viewModel()

        val failed = await(viewModel) { it.content is ArchiveViewContent.Failed }.content as ArchiveViewContent.Failed
        assertTrue(failed.detail != null)

        archives.contents = { IoResult.Success(tree) }
        viewModel.retry()

        assertEquals(3, loadedRows(viewModel).size)
        assertEquals(2, archives.reads.size)
    }

    @Test
    fun `목록 암호화 압축 파일은 비밀번호를 묻고 답을 받아 읽는다`() {
        var received: String? = null
        archives.contents = { ask ->
            received = ask.passwordFor("a.zip", ArchivePasswordPrompt.FIRST)
            IoResult.Success(tree)
        }
        val viewModel = viewModel()

        val request = viewModel.password.request.value!!
        assertEquals("a.zip", request.archiveName)
        assertEquals(ArchivePasswordPrompt.FIRST, request.prompt)

        viewModel.password.answer(request.id, "secret")

        assertEquals(3, loadedRows(viewModel).size)
        assertEquals("secret", received)
        assertNull(viewModel.password.request.value)
    }

    @Test
    fun `비밀번호 질문에서 취소하면 읽기를 끝내고 화면을 닫으라고 요청한다`() {
        archives.contents = { ask ->
            ask.passwordFor("a.zip", ArchivePasswordPrompt.FIRST)
            IoResult.Success(tree)
        }
        val viewModel = viewModel()

        viewModel.password.cancel(viewModel.password.request.value!!.id)

        assertEquals(Unit, viewModel.password.closeRequest.value)
        assertNull(viewModel.password.request.value)
        assertEquals(ArchiveViewContent.Loading, viewModel.uiState.value.content)
    }

    @Test
    fun `바꿀 수 있는 압축 파일은 목록을 다 읽은 뒤에만 추가하고 고칠 수 있다`() {
        archives.contents = { IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")) }
        val failed = viewModel()
        archives.contents = { IoResult.Success(tree) }
        val loaded = viewModel()
        val other = viewModel(SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/b.rar")))

        val states = listOf(
            await(failed) { it.content is ArchiveViewContent.Failed },
            await(loaded) { it.content is ArchiveViewContent.Loaded },
            await(other) { it.content is ArchiveViewContent.Loaded },
        )

        assertEquals(listOf(false, true, false), states.map { it.canAdd })
        assertEquals(listOf(false, true, false), states.map { it.canEdit })
    }

    @Test
    fun `고른 항목을 고른 폴더에 넣고 선택을 비우며 끝나면 목록과 로컬 목록을 다시 읽는다`() {
        val viewModel = viewModel()
        loadedRows(viewModel)
        val selection = pickingSelection("/local/x.txt", "/local/y.txt")

        viewModel.edit.addPicked { selection.submit()?.let { PickedEntries(it, listOf("dir")) } }

        assertEquals(listOf(Triple(setOf("/local/x.txt", "/local/y.txt"), "/s/a.zip", listOf("dir"))), archiveAdds.calls)
        assertEquals(SelectionState.Default, selection.state.value)
        awaitRows(viewModel) { true }
        assertEquals(2, archives.reads.size)
        assertEquals(1, localNav.refreshCount)
    }

    @Test
    fun `넣을 수 없는 압축 파일이면 고른 항목을 꺼내지 않는다`() {
        val viewModel = viewModel(SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/b.rar")))
        loadedRows(viewModel)
        val selection = pickingSelection("/local/x.txt")

        viewModel.edit.addPicked { selection.submit()?.let { PickedEntries(it, emptyList()) } }

        assertEquals(emptyList<Any>(), archiveAdds.calls)
        assertTrue(selection.state.value is SelectionState.MultiSelect)
    }

    @Test
    fun `지금 폴더는 루트부터 들어간 폴더 이름들이다`() {
        val viewModel = viewModel()
        assertEquals(emptyList<String>(), viewModel.currentFolder())
        viewModel.onRowClick(loadedRows(viewModel).first { it.kind == ArchiveEntryRowKind.FOLDER })
        awaitRows(viewModel) { rows -> rows.singleOrNull()?.name == "in.txt" }

        assertEquals(listOf("dir"), viewModel.currentFolder())
    }

    @Test
    fun `고른 항목의 정보를 열면 크기를 채우고 선택은 그대로이며 닫으면 정보가 사라진다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows.first { it.name == "dir" })
        viewModel.onRowClick(rows.first { it.name == "a.txt" })

        viewModel.info.show()

        // 크기 합 계산은 주입한 테스트 디스패처에서 바로 끝나므로, 크기가 채워진 상태를 고르는 데만 쓴다
        val summary = runBlocking { withTimeout(5_000) { viewModel.info.summary.first { it?.size !is SizeInfo.Loading } } }
        assertEquals(SelectionSummary.Multiple(count = 2, size = SizeInfo.Exact(readableFileSize_td(2))), summary)
        assertEquals(listOf("dir", "a.txt"), selectedNames(viewModel))
        viewModel.info.dismiss()
        assertNull(viewModel.info.summary.value)
    }

    @Test
    fun `아무것도 고르지 않은 다중 선택이면 개수 0과 크기 0을 보인다`() {
        val viewModel = viewModel()
        viewModel.startMultiSelect(loadedRows(viewModel).first { it.name == "a.txt" })
        viewModel.replaceSelection(emptyList())

        viewModel.info.show()

        val summary = runBlocking { withTimeout(5_000) { viewModel.info.summary.first { it?.size !is SizeInfo.Loading } } }
        assertEquals(SelectionSummary.Multiple(count = 0, size = SizeInfo.Exact(readableFileSize_td(0))), summary)
    }

    @Test
    fun `목록을 다 읽지 않았으면 다중 선택 중이어도 정보를 열지 않는다`() {
        archives.contents = { IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")) }
        val viewModel = viewModel()
        await(viewModel) { it.content is ArchiveViewContent.Failed }
        viewModel.startMultiSelect(ArchiveEntryRow("a.txt", ArchiveEntryRowKind.FILE, "", "", ArchiveEntryKey.Item(2)))

        viewModel.info.show()

        assertNull(viewModel.info.summary.value)
    }

    @Test
    fun `다중 선택이 아니면 정보를 열지 않는다`() {
        val viewModel = viewModel()
        loadedRows(viewModel)

        viewModel.info.show()

        assertNull(viewModel.info.summary.value)
    }

    @Test
    fun `하나만 고른 항목을 이름 변경 대상으로 꺼내며 선택을 비운다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows.first { it.name == "a.txt" })

        val target = viewModel.edit.submitRename()

        assertEquals(ArchiveEntryTarget("/s/a.zip", TEST_LISTING, emptyList(), ArchiveEntryKey.Item(2)), target)
        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
    }

    @Test
    fun `둘 이상 골랐거나 바꿀 수 없는 압축 파일이면 이름 변경 대상을 꺼내지 않고 선택을 그대로 둔다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows[0])
        viewModel.replaceSelection(rows.take(2))
        val other = viewModel(SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/b.rar")))
        other.startMultiSelect(loadedRows(other).first())

        assertNull(viewModel.edit.submitRename())
        assertNull(other.edit.submitRename())
        assertTrue(viewModel.uiState.value.selection is ArchiveViewSelection.MultiSelect)
        assertTrue(other.uiState.value.selection is ArchiveViewSelection.MultiSelect)
    }

    @Test
    fun `같은 이름이 없으면 덮어쓰지 않고 바로 바꾸고 끝나면 목록과 로컬 목록을 다시 읽는다`() {
        val viewModel = viewModel()
        val target = renameTargetOf(viewModel, "a.txt")

        viewModel.edit.rename(target, "c.txt")

        assertEquals(listOf(Triple(target, "c.txt", false)), archiveEdits.renames)
        assertEquals(2, archives.reads.size)
        assertEquals(1, localNav.refreshCount)
    }

    @Test
    fun `같은 종류의 같은 이름이 있으면 확인을 기다렸다가 확인하면 덮어쓰기로 바꾼다`() {
        val viewModel = viewModel()
        val target = renameTargetOf(viewModel, "a.txt")

        viewModel.edit.rename(target, "b.txt")

        assertEquals(RenameOverwrite.REPLACE_FILE, viewModel.edit.pendingRename.value?.overwrite)
        assertTrue(archiveEdits.renames.isEmpty())
        viewModel.edit.confirmRename()
        assertEquals(listOf(Triple(target, "b.txt", true)), archiveEdits.renames)
        assertNull(viewModel.edit.pendingRename.value)
    }

    @Test
    fun `종류가 다른 같은 이름은 입력 오류로 보이고 같은 종류는 오류가 아니다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        val file = rows.first { it.name == "a.txt" }

        assertEquals(setOf(FileNameError.EXISTS_AS_OTHER_TYPE), viewModel.edit.validateRename(file, "dir"))
        assertEquals(emptySet<FileNameError>(), viewModel.edit.validateRename(file, "b.txt"))
        assertEquals(setOf(FileNameError.CONTAINS_PATH_SEPARATOR), viewModel.edit.validateRename(file, "x/y"))
    }

    @Test
    fun `고른 항목들을 삭제 대상으로 꺼내며 선택을 비운다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows[0])
        viewModel.replaceSelection(rows.take(2))

        val selection = viewModel.edit.submitDelete()

        assertEquals(ArchiveEntrySelection("/s/a.zip", TEST_LISTING, emptyList(), rows.take(2).mapTo(HashSet()) { it.key }), selection)
        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
    }

    @Test
    fun `아무것도 고르지 않았거나 바꿀 수 없는 압축 파일이면 삭제 대상을 꺼내지 않고 선택을 그대로 둔다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows[0])
        viewModel.replaceSelection(emptyList())
        val other = viewModel(SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/b.rar")))
        other.startMultiSelect(loadedRows(other).first())

        assertNull(viewModel.edit.submitDelete())
        assertNull(other.edit.submitDelete())
        assertTrue(viewModel.uiState.value.selection is ArchiveViewSelection.MultiSelect)
        assertTrue(other.uiState.value.selection is ArchiveViewSelection.MultiSelect)
    }

    @Test
    fun `꺼낸 항목들을 지우고 끝나면 목록과 로컬 목록을 다시 읽는다`() {
        val viewModel = viewModel()
        viewModel.startMultiSelect(loadedRows(viewModel).first { it.name == "a.txt" })
        val selection = checkNotNull(viewModel.edit.submitDelete())

        viewModel.edit.delete(selection)

        assertEquals(listOf(selection), archiveEdits.deletes)
        assertEquals(2, archives.reads.size)
        assertEquals(1, localNav.refreshCount)
    }

    @Test
    fun `고른 항목으로 이동 모드에 들어가 폴더를 옮겨 다니다 확인하면 지금 폴더로 옮기고 다시 읽는다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        val file = rows.first { it.name == "a.txt" }
        viewModel.startMultiSelect(file)

        viewModel.startMove()
        assertEquals(ArchiveViewSelection.Moving, viewModel.uiState.value.selection)
        viewModel.onRowClick(rows.first { it.kind == ArchiveEntryRowKind.FOLDER })
        awaitRows(viewModel) { it.singleOrNull()?.name == "in.txt" }
        viewModel.confirmMove()
        viewModel.confirmMove()

        val selection = ArchiveEntrySelection("/s/a.zip", TEST_LISTING, emptyList(), setOf(file.key))
        assertEquals(listOf(selection to listOf("dir")), archiveEdits.moves)
        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
        assertEquals(2, archives.reads.size)
        assertEquals(1, localNav.refreshCount)
    }

    @Test
    fun `이동 모드의 뒤로가기는 바깥 폴더로 가고 루트에서는 화면을 닫지 않고 이동 모드만 끝낸다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        viewModel.startMultiSelect(rows.first { it.name == "a.txt" })
        viewModel.startMove()
        viewModel.onRowClick(rows.first { it.kind == ArchiveEntryRowKind.FOLDER })
        awaitRows(viewModel) { it.singleOrNull()?.name == "in.txt" }

        var closed = false
        viewModel.onBackPressed { closed = true }
        awaitRows(viewModel) { it.size == 3 }
        assertEquals(ArchiveViewSelection.Moving, viewModel.uiState.value.selection)
        viewModel.onBackPressed { closed = true }

        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
        assertFalse(closed)
        assertEquals(emptyList<Pair<ArchiveEntrySelection, List<String>>>(), archiveEdits.moves)
    }

    @Test
    fun `이동 모드를 취소하면 옮기지 않고 기본 모드로 돌아간다`() {
        val viewModel = viewModel()
        viewModel.startMultiSelect(loadedRows(viewModel).first { it.name == "a.txt" })
        viewModel.startMove()

        viewModel.cancelMove()
        viewModel.confirmMove()

        assertEquals(ArchiveViewSelection.None, viewModel.uiState.value.selection)
        assertEquals(emptyList<Pair<ArchiveEntrySelection, List<String>>>(), archiveEdits.moves)
    }

    @Test
    fun `고른 폴더 안이나 고른 항목이 있는 폴더로는 옮기지 않고 거부를 알린다`() {
        val viewModel = viewModel()
        val rows = loadedRows(viewModel)
        val folder = rows.first { it.kind == ArchiveEntryRowKind.FOLDER }
        viewModel.startMultiSelect(folder)
        viewModel.startMove()
        viewModel.onRowClick(folder)
        awaitRows(viewModel) { it.singleOrNull()?.name == "in.txt" }
        viewModel.confirmMove()

        viewModel.onBackPressed {}
        val root = awaitRows(viewModel) { it.size == 3 }
        viewModel.startMultiSelect(root.first { it.name == "a.txt" })
        viewModel.startMove()
        viewModel.confirmMove()

        assertEquals(emptyList<Pair<ArchiveEntrySelection, List<String>>>(), archiveEdits.moves)
        assertEquals(
            listOf(NoticeMessage.DestinationInsideSource(RelocateOperation.MOVE, "dir"), NoticeMessage.SameDestination(RelocateOperation.MOVE)),
            notices.failures
        )
    }

    @Test
    fun `바꿀 수 없는 압축 파일이면 이동 모드에 들어가지 않고 선택을 그대로 둔다`() {
        val viewModel = viewModel(SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/b.rar")))
        viewModel.startMultiSelect(loadedRows(viewModel).first())

        viewModel.startMove()

        assertTrue(viewModel.uiState.value.selection is ArchiveViewSelection.MultiSelect)
    }

    @Test
    fun `목록을 다 읽지 않았거나 다중 선택이 아니면 이름 변경·삭제·이동 대상을 꺼내지 않고 선택을 그대로 둔다`() {
        archives.contents = { IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")) }
        val unloaded = viewModel()
        await(unloaded) { it.content is ArchiveViewContent.Failed }
        unloaded.startMultiSelect(ArchiveEntryRow("a.txt", ArchiveEntryRowKind.FILE, "", "", ArchiveEntryKey.Item(2)))
        archives.contents = { IoResult.Success(tree) }
        val notSelecting = viewModel()
        loadedRows(notSelecting)

        assertNull(unloaded.edit.submitRename())
        assertNull(unloaded.edit.submitDelete())
        unloaded.startMove()
        assertTrue(unloaded.uiState.value.selection is ArchiveViewSelection.MultiSelect)
        assertNull(notSelecting.edit.submitRename())
        assertNull(notSelecting.edit.submitDelete())
        assertEquals(ArchiveViewSelection.None, notSelecting.uiState.value.selection)
    }

    @Test
    fun `목록을 다 읽지 않았으면 이름 검증은 판정할 수 없다는 오류를 돌려준다`() {
        archives.contents = { IoResult.ItemFailed(FailureReason.UnreadableArchive("a.zip")) }
        val viewModel = viewModel()
        await(viewModel) { it.content is ArchiveViewContent.Failed }

        val errors = viewModel.edit.validateRename(ArchiveEntryRow("a.txt", ArchiveEntryRowKind.FILE, "", "", ArchiveEntryKey.Item(2)), "b.txt")

        assertEquals(setOf(FileNameError.UNVERIFIABLE_LOCATION), errors)
    }

    @Test
    fun `꺼낸 뒤 목록을 다시 읽었으면 같은 이름을 판정하지 않고 덮어쓰지 않는 실행을 한다`() {
        val viewModel = viewModel()
        loadedRows(viewModel)
        val staleTarget = ArchiveEntryTarget("/s/a.zip", ArchiveListingId("old"), emptyList(), ArchiveEntryKey.Item(2))

        viewModel.edit.rename(staleTarget, "b.txt")

        assertEquals(listOf(Triple(staleTarget, "b.txt", false)), archiveEdits.renames)
        assertNull(viewModel.edit.pendingRename.value)
    }

    @Test
    fun `정보를 연 뒤 목록을 다시 읽어도 정보는 연 때의 목록 그대로다`() {
        val viewModel = viewModel()
        viewModel.startMultiSelect(loadedRows(viewModel).first { it.name == "a.txt" })
        viewModel.info.show()
        val opened = runBlocking { withTimeout(5_000) { viewModel.info.summary.first { it?.size !is SizeInfo.Loading } } }

        archives.contents = { IoResult.Success(ArchiveFolder(tree.entries.filterNot { it.name == "a.txt" })) }
        viewModel.retry()
        awaitRows(viewModel) { rows -> rows.none { it.name == "a.txt" } }

        assertEquals(opened, viewModel.info.summary.value)
    }

    @Test
    fun `이미 끝난 비밀번호 질문에 답하거나 취소해도 지금 질문에 적용하지 않는다`() {
        archives.contents = { ask ->
            ask.passwordFor("a.zip", ArchivePasswordPrompt.FIRST)
            ask.passwordFor("a.zip", ArchivePasswordPrompt.WRONG)
            IoResult.Success(tree)
        }
        val viewModel = viewModel()
        val first = viewModel.password.request.value!!.id
        viewModel.password.answer(first, "x")
        val second = viewModel.password.request.value!!

        viewModel.password.answer(first, "y")
        viewModel.password.cancel(first)

        assertEquals(second, viewModel.password.request.value)
        assertEquals(ArchivePasswordPrompt.WRONG, second.prompt)
        assertNull(viewModel.password.closeRequest.value)
    }

    /** [name] 행 하나를 골라 이름 변경 대상으로 꺼낸다. */
    private fun renameTargetOf(viewModel: ArchiveViewViewModel, name: String): ArchiveEntryTarget {
        viewModel.startMultiSelect(loadedRows(viewModel).first { it.name == name })
        return checkNotNull(viewModel.edit.submitRename())
    }

    @Test
    fun `프로세스가 다시 시작된 뒤 저장한 폴더가 없으면 루트로 돌아간다`() {
        val viewModel = viewModel(SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/a.zip", "folderNames" to arrayListOf("gone"))))

        assertEquals(3, loadedRows(viewModel).size)
        assertEquals(emptyList<String>(), viewModel.uiState.value.folderNames)
    }

    /** `/s/a.zip`을 보는 ViewModel을 만든다. */
    private fun viewModel(handle: SavedStateHandle = SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to "/s/a.zip"))) =
        ArchiveViewViewModel(
            handle, ArchiveViewUseCase(archives), SortModeUseCase(sortPreference), ArchiveAddUseCase(orchestrator, archiveAdds, modifiability),
            ArchiveEditUseCase(orchestrator, notices, archiveEdits, modifiability), ConflictCheckUseCase(notices, ExactNameMatching), FileNavigatorUseCase(localNav, localNav),
            dispatcher
        )

    /** 고르는 화면에서 [paths]를 고른 다중 선택 상태를 만든다. */
    private fun pickingSelection(vararg paths: String) = SelectionStateHolder<Nothing, Nothing>().apply {
        paths.forEachIndexed { index, path -> if (index == 0) startMultiSelect(localItem(path)) else add(localItem(path)) }
    }

    private fun localItem(path: String) =
        FileHolderItem(path = path, isDirectory = false, name = path.substringAfterLast("/"), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L)

    /** 다중 선택 상태가 될 때까지 기다려 선택된 행의 이름을 화면 순서로 돌려준다. */
    private fun selectedNames(viewModel: ArchiveViewViewModel): List<String> =
        (await(viewModel) { it.selection is ArchiveViewSelection.MultiSelect }.selection as ArchiveViewSelection.MultiSelect).selected.map { it.name }

    /** 목록을 다 읽은 상태가 될 때까지 기다려 그 행들을 돌려준다. */
    private fun loadedRows(viewModel: ArchiveViewViewModel) = awaitRows(viewModel) { true }

    /** 다 읽은 상태의 행들이 [predicate]를 만족할 때까지 기다린다. */
    private fun awaitRows(viewModel: ArchiveViewViewModel, predicate: (List<ArchiveEntryRow>) -> Boolean) =
        (await(viewModel) { state -> (state.content as? ArchiveViewContent.Loaded)?.rows?.let(predicate) == true }.content as ArchiveViewContent.Loaded).rows

    /** 화면 상태가 [predicate]를 만족할 때까지 기다린다. 정렬은 주입한 테스트 디스패처에서 바로 끝나므로, 기대하는 상태를 고르는 데만 쓴다. */
    private fun await(viewModel: ArchiveViewViewModel, predicate: (ArchiveViewUiState) -> Boolean): ArchiveViewUiState =
        runBlocking { withTimeout(TIMEOUT_MILLIS) { viewModel.uiState.first(predicate) } }

    private companion object {
        /** 상태를 기다리는 최대 시간. */
        const val TIMEOUT_MILLIS = 5_000L
    }
}
