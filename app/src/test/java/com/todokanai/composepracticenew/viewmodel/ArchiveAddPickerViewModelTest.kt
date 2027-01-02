package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.ui.model.DirectoryItem
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.todokanai.composepracticenew.model.FileHolderItem as DomainItem

@OptIn(ExperimentalCoroutinesApi::class)
class ArchiveAddPickerViewModelTest {

    private val nav = PickerNavigator()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        nav.items["/s/dir"] = listOf(domainFile("/s/dir/a.zip"), domainFile("/s/dir/x.txt"), domainFolder("/s/dir/sub"))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `열면 압축 파일이 있는 폴더로 이동하고 넣을 폴더와 함께 열린다`() {
        val viewModel = viewModel()

        viewModel.open(ArchiveFolderPath(listOf("docs")))

        assertTrue(viewModel.isOpen.value)
        assertEquals(listOf("/s/dir"), nav.navigations)
    }

    @Test
    fun `시작 폴더를 읽을 수 없으면 열지 않는다`() {
        nav.rejected += "/s/dir"
        val viewModel = viewModel()

        viewModel.open(ArchiveFolderPath.ROOT)

        assertFalse(viewModel.isOpen.value)
    }

    @Test
    fun `이미 열려 있으면 다시 열어도 고르던 폴더를 시작 폴더로 되돌리지 않는다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)
        viewModel.openFolder(folder("/s/dir/sub"))

        viewModel.open(ArchiveFolderPath.ROOT)

        assertEquals(listOf("/s/dir", "/s/dir/sub"), nav.navigations)
    }

    @Test
    fun `시작 폴더로 이동하는 동안 다시 열어도 이동을 한 번만 한다`() {
        val gate = CompletableDeferred<Unit>()
        nav.gate = gate
        val viewModel = viewModel()

        viewModel.open(ArchiveFolderPath.ROOT)
        viewModel.open(ArchiveFolderPath.ROOT)
        gate.complete(Unit)

        assertEquals(listOf("/s/dir"), nav.navigations)
        assertTrue(viewModel.isOpen.value)
    }

    @Test
    fun `폴더를 여는 동안 들어온 다른 폴더·경로·뒤로가기 입력은 버린다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)
        val gate = CompletableDeferred<Unit>()
        nav.gate = gate

        viewModel.openFolder(folder("/s/dir/sub"))
        viewModel.openFolder(folder("/s/dir/other"))
        viewModel.dirTreeStateHolder.onDirClick(DirectoryItem("s", "/s"))
        viewModel.onBackPressed()
        gate.complete(Unit)

        assertEquals(listOf("/s/dir", "/s/dir/sub"), nav.navigations)
        assertEquals("/s/dir/sub", nav.listingRequest.value?.path)
    }

    @Test
    fun `폴더를 여는 동안에는 길게 누르거나 파일을 눌러도 다중 선택을 시작하지 않는다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)
        val gate = CompletableDeferred<Unit>()
        nav.gate = gate

        viewModel.openFolder(folder("/s/dir/sub"))
        assertFalse(viewModel.tryStartMultiSelect(file("/s/dir/x.txt")))
        viewModel.select(file("/s/dir/x.txt"))
        gate.complete(Unit)

        assertEquals("/s/dir/sub", nav.listingRequest.value?.path)
        assertEquals(SelectionState.Default, viewModel.selectionState.value)
        assertTrue(viewModel.tryStartMultiSelect(file("/s/dir/sub/x.txt")))
    }

    @Test
    fun `폴더 열기가 거부된 뒤에는 다음 이동 입력을 받는다`() {
        nav.rejected += "/s/dir/sub"
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)

        viewModel.openFolder(folder("/s/dir/sub"))
        viewModel.onBackPressed()

        assertEquals("/s", nav.listingRequest.value?.path)
    }

    @Test
    fun `파일을 누르면 고르고 확인하면 고른 항목과 넣을 폴더를 꺼내며 화면을 닫는다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath(listOf("docs")))
        viewModel.select(file("/s/dir/x.txt"))
        viewModel.select(file("/s/dir/a.zip"))

        val picked = viewModel.submit()

        assertEquals(listOf("/s/dir/x.txt", "/s/dir/a.zip"), picked?.selection?.items?.map { it.path })
        assertEquals(ArchiveFolderPath(listOf("docs")), picked?.targetFolder)
        assertFalse(viewModel.isOpen.value)
        assertEquals(SelectionState.Default, viewModel.selectionState.value)
        assertNull(viewModel.submit())
    }

    @Test
    fun `고른 항목이 없으면 꺼내지 않고 열린 채로 둔다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)

        assertNull(viewModel.submit())
        assertTrue(viewModel.isOpen.value)
    }

    @Test
    fun `닫혀 있으면 고른 항목이 있어도 꺼내지 않는다`() {
        val viewModel = viewModel()
        viewModel.tryStartMultiSelect(file("/s/dir/x.txt"))

        assertNull(viewModel.submit())
    }

    @Test
    fun `뒤로가기는 선택을 비우고 바깥 폴더로 가며 볼륨 루트에서 화면을 닫는다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)
        viewModel.select(file("/s/dir/x.txt"))

        viewModel.onBackPressed()
        assertEquals(SelectionState.Default, viewModel.selectionState.value)
        assertEquals(listOf("/s/dir"), nav.navigations)

        viewModel.onBackPressed()
        assertEquals(listOf("/s/dir", "/s"), nav.navigations)
        assertTrue(viewModel.isOpen.value)

        viewModel.onBackPressed()
        assertFalse(viewModel.isOpen.value)
    }

    @Test
    fun `다중 선택은 다시 조회한 목록에 없는 항목을 뺀다`() {
        val viewModel = viewModel()
        viewModel.open(ArchiveFolderPath.ROOT)
        viewModel.select(file("/s/dir/x.txt"))
        viewModel.select(file("/s/dir/a.zip"))

        nav.relist("/s/dir", listOf(domainFile("/s/dir/a.zip")))

        assertEquals(listOf("/s/dir/a.zip"), viewModel.selectionState.value.selected.map { it.path })
    }

    @Test
    fun `프로세스가 다시 시작되면 고르는 화면은 닫힌 채로 시작한다`() {
        val first = viewModel()
        first.open(ArchiveFolderPath(listOf("docs")))
        first.openFolder(folder("/s/dir/sub"))
        val saved = SavedStateHandle(first.savedKeys())
        val navigationsBefore = nav.navigations.size

        val restored = viewModel(saved)

        assertFalse(restored.isOpen.value)
        assertEquals(navigationsBefore, nav.navigations.size)
    }

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle(mapOf(ArchiveViewViewModel.ARG_ARCHIVE_PATH to ARCHIVE))) =
        ArchiveAddPickerViewModel(handle, FileNavigatorUseCase(nav, nav), dispatcher).also { handles[it] = handle }

    private val handles = HashMap<ArchiveAddPickerViewModel, SavedStateHandle>()

    private fun ArchiveAddPickerViewModel.savedKeys(): Map<String, Any?> {
        val handle = checkNotNull(handles[this])
        return handle.keys().associateWith { handle.get<Any?>(it) }
    }

    private fun file(path: String) = item(path, isDirectory = false)

    private fun folder(path: String) = item(path, isDirectory = true)

    private fun item(path: String, isDirectory: Boolean) =
        FileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast("/"), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = StorageKind.REMOTE)

    private fun domainFile(path: String) = DomainItem(path, isDirectory = false, name = path.substringAfterLast("/"), sizeBytes = 0L, lastModifiedMillis = 0L)

    private fun domainFolder(path: String) = DomainItem(path, isDirectory = true, name = path.substringAfterLast("/"), sizeBytes = null, lastModifiedMillis = 0L)

    private companion object {
        const val ARCHIVE = "/s/dir/a.zip"
    }
}

private class PickerNavigator : FileNavigatorRepository, StoragePathRules {
    override val listingRequest = MutableStateFlow<ListingRequest?>(null)
    override val directoryListing = MutableStateFlow<DirectoryListing>(DirectoryListing.NoPath)

    val items = HashMap<String, List<DomainItem>>()

    val rejected = HashSet<String>()

    val navigations = mutableListOf<String>()

    var gate: CompletableDeferred<Unit>? = null

    private var generation = 0L

    override suspend fun navigate(path: String): NavigateResult {
        navigations += path
        gate?.await()
        if (path in rejected) return NavigateResult.Rejected
        relist(path, items[path].orEmpty())
        return NavigateResult.Navigated
    }

    fun relist(path: String, listed: List<DomainItem>) {
        val request = ListingRequest(path, ++generation)
        listingRequest.value = request
        directoryListing.value = DirectoryListing.Loaded(request, listed, unreadable = emptyList())
    }

    override fun refresh() {}
    override fun getParentPath(path: String): String? = if (path == "/s") null else path.substringBeforeLast('/')
    override fun displayNameOf(path: String): String = path.substringAfterLast('/')
}
