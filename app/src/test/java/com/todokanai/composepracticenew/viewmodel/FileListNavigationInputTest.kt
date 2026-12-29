package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ExactNameMatching
import com.todokanai.composepracticenew.FixedMessages
import com.todokanai.composepracticenew.GrantedProtection
import com.todokanai.composepracticenew.InMemorySortPreference
import com.todokanai.composepracticenew.NoOpFailureRecorder
import com.todokanai.composepracticenew.NoOpNotifier
import com.todokanai.composepracticenew.NoStorageNameRules
import com.todokanai.composepracticenew.RecordingFileLauncher
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.RecordingProgressReporter
import com.todokanai.composepracticenew.UnexpectedQuestions
import com.todokanai.composepracticenew.ViewableArchives
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.FileActionRepository
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNameUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.usecase.LocalFileOperationUseCase
import com.todokanai.composepracticenew.usecase.OpenFileUseCase
import com.todokanai.composepracticenew.usecase.SortModeUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class FileListNavigationInputTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val nav = GatedNavigator()
    private val launcher = RecordingFileLauncher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `폴더를 여는 동안 들어온 다른 폴더·파일·경로·뒤로가기 입력은 버린다`() {
        val viewModel = viewModel()

        viewModel.openItem(folder("/s/dir/slow"))
        viewModel.openItem(folder("/s/dir/other"))
        viewModel.openItem(file("/s/dir/x.txt"))
        viewModel.dirTreeStateHolder.onDirClick(DirectoryItem("s", "/s"))
        viewModel.onBackPressed()
        nav.gate.complete(Unit)

        assertEquals(listOf("/s/dir/slow"), nav.requested)
        assertEquals("/s/dir/slow", nav.currentPath.value)
        assertEquals(emptyList<String>(), launcher.launched)
    }

    @Test
    fun `뒤로가기로 이동하는 동안 누른 폴더와 경로는 버린다`() {
        val viewModel = viewModel()

        viewModel.onBackPressed()
        viewModel.openItem(folder("/s/dir/sub"))
        viewModel.dirTreeStateHolder.onDirClick(DirectoryItem("dir", "/s/dir"))
        nav.gate.complete(Unit)

        assertEquals(listOf("/s"), nav.requested)
    }

    @Test
    fun `경로로 이동하는 동안 누른 폴더와 뒤로가기는 버린다`() {
        val viewModel = viewModel()

        viewModel.dirTreeStateHolder.onDirClick(DirectoryItem("s", "/s"))
        viewModel.openItem(folder("/s/dir/sub"))
        viewModel.onBackPressed()
        nav.gate.complete(Unit)

        assertEquals(listOf("/s"), nav.requested)
    }

    @Test
    fun `폴더를 여는 동안에는 선택을 시작하지 않고 다 열면 시작한다`() {
        val viewModel = viewModel()
        var started = 0

        viewModel.openItem(folder("/s/dir/slow"))
        viewModel.startSelection { started++ }
        assertEquals(0, started)

        nav.gate.complete(Unit)
        viewModel.startSelection { started++ }
        assertEquals(1, started)
    }

    private fun viewModel(): FileListViewModel {
        val notices = RecordingOperationNotices()
        val orchestrator = FileOperationOrchestrator(
            NoOpNotifier, RecordingProgressReporter(), notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, CoroutineScope(dispatcher)
        )
        return FileListViewModel(
            FileNavigatorUseCase(nav, nav),
            LocalItemOpener(OpenFileUseCase(nav, launcher, notices), ArchiveViewUseCase(ViewableArchives())),
            SortModeUseCase(InMemorySortPreference()),
            LocalFileOperationUseCase(orchestrator, notices, unexpectedFileActions(), FileNameUseCase(NoStorageNameRules), nav),
            ConflictCheckUseCase(notices, ExactNameMatching),
            FixedMessages,
            dispatcher
        )
    }

    private fun unexpectedFileActions(): FileActionRepository =
        Proxy.newProxyInstance(FileActionRepository::class.java.classLoader, arrayOf(FileActionRepository::class.java)) { _, method, _ ->
            throw AssertionError("이동 입력이 파일 작업을 불렀다: ${method.name}")
        } as FileActionRepository

    private fun folder(path: String) = item(path, isDirectory = true)

    private fun file(path: String) = item(path, isDirectory = false)

    private fun item(path: String, isDirectory: Boolean) =
        FileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L)

    private class GatedNavigator : FileNavigatorRepository, StoragePathRules {
        override val currentPath = MutableStateFlow<String?>("/s/dir")
        override val listingRequest = MutableStateFlow<ListingRequest?>(null)
        override val directoryListing = MutableStateFlow<DirectoryListing>(DirectoryListing.NoPath)
        val gate = CompletableDeferred<Unit>()
        val requested = mutableListOf<String>()

        override suspend fun navigate(path: String): NavigateResult {
            requested += path
            gate.await()
            currentPath.value = path
            return NavigateResult.Navigated
        }

        override fun refresh() {}
        override fun getParentPath(path: String): String? = path.substringBeforeLast('/', "").ifEmpty { null }
        override fun displayNameOf(path: String): String = path.substringAfterLast('/')
    }
}
