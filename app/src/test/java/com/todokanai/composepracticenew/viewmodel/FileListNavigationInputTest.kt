package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.RecordingFileLauncher
import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.StorageKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FileListNavigationInputTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val nav = GatedLocalNavigator()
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
        assertEquals("/s/dir/slow", nav.listingRequest.value?.path)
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
        assertFalse(viewModel.tryStartSelection { started++ })
        assertEquals(0, started)

        nav.gate.complete(Unit)
        assertTrue(viewModel.tryStartSelection { started++ })
        assertEquals(1, started)
    }

    private fun viewModel() = fileListViewModel(nav, launcher, dispatcher)

    private fun folder(path: String) = item(path, isDirectory = true)

    private fun file(path: String) = item(path, isDirectory = false)

    private fun item(path: String, isDirectory: Boolean) =
        FileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = StorageKind.REMOTE)
}
