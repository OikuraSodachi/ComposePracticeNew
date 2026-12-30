package com.todokanai.composepracticenew.compose.frag

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.RecordingFileLauncher
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.ViewableArchives
import com.todokanai.composepracticenew.compose.listview.LocalTransferActions
import com.todokanai.composepracticenew.compose.listview.SelectionInfoActions
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.SearchBatch
import com.todokanai.composepracticenew.model.SearchQuery
import com.todokanai.composepracticenew.model.StorageVolumeInfo
import com.todokanai.composepracticenew.repository.FileSearchRepository
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase
import com.todokanai.composepracticenew.usecase.FileSearchUseCase
import com.todokanai.composepracticenew.usecase.OpenFileUseCase
import com.todokanai.composepracticenew.viewmodel.ChildCountSource
import com.todokanai.composepracticenew.viewmodel.FileSearchViewModel
import com.todokanai.composepracticenew.viewmodel.GatedLocalNavigator
import com.todokanai.composepracticenew.viewmodel.LocalItemOpener
import com.todokanai.composepracticenew.viewmodel.LocalSelectionActions
import com.todokanai.composepracticenew.viewmodel.fileListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FileListFragNavigationInputTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val nav = GatedLocalNavigator().apply {
        directoryListing.value = DirectoryListing.Loaded(
            ListingRequest("/s/dir", 0L), listOf(item("/s/dir/slow", isDirectory = true), item("/s/dir/x.txt", isDirectory = false)), emptyList()
        )
    }
    private val launcher = RecordingFileLauncher()
    private val listViewModel by lazy { fileListViewModel(nav, launcher, Dispatchers.Unconfined) }
    private val searchViewModel by lazy {
        FileSearchViewModel(
            FileSearchUseCase(FixedSearchResult(item("/s/found", isDirectory = true)), SingleVolume, nav, nav),
            LocalItemOpener(OpenFileUseCase(nav, launcher, RecordingOperationNotices()), ArchiveViewUseCase(ViewableArchives())),
            Dispatchers.Unconfined
        )
    }
    private val started = mutableListOf<String>()
    private val replaced = mutableListOf<List<String>>()

    @Test
    fun `폴더를 여는 동안 길게 눌러 끌면 선택도 드래그도 시작하지 않고 다 열면 시작한다`() {
        showList()
        composeRule.onNodeWithText("slow").performClick()

        longPressAndDrag("x.txt")
        assertEquals(emptyList<String>(), started)
        assertEquals(emptyList<List<String>>(), replaced)

        nav.gate.complete(Unit)
        composeRule.waitForIdle()
        longPressAndDrag("x.txt")
        assertEquals(listOf("/s/dir/x.txt"), started)
        assertEquals(listOf("/s/dir/x.txt"), replaced.first())
    }

    @Test
    fun `목록이 폴더를 여는 동안 누른 검색 결과로는 이동하지 않는다`() {
        showList()
        composeRule.onNodeWithText("slow").performClick()
        composeRule.runOnIdle {
            searchViewModel.open()
            searchViewModel.onQueryChange("found")
        }
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)

        composeRule.onNodeWithText("/s").performClick()
        nav.gate.complete(Unit)
        composeRule.waitForIdle()

        assertEquals(listOf("/s/dir/slow"), nav.requested)
    }

    @Test
    fun `검색을 열면 열려 있던 정렬 다이얼로그가 닫히고 검색을 닫아도 다시 뜨지 않는다`() {
        val sortOption = text(R.string.sort_by_size_descending)
        showList()
        composeRule.onNodeWithText(text(R.string.btn_more)).performClick()
        composeRule.onNodeWithText(text(R.string.btn_sort)).performClick()
        composeRule.onNodeWithText(sortOption).assertExists()

        composeRule.runOnIdle { searchViewModel.open() }
        composeRule.onNodeWithText(sortOption).assertDoesNotExist()
        composeRule.runOnIdle { searchViewModel.close() }

        composeRule.onNodeWithText("slow").assertExists()
        composeRule.onNodeWithText(sortOption).assertDoesNotExist()
    }

    private fun text(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private fun longPressAndDrag(name: String) {
        composeRule.onNodeWithText(name).performTouchInput {
            down(center)
            advanceEventTime(LONG_PRESS_MILLIS)
            moveBy(Offset(0f, 1f))
            up()
        }
        composeRule.waitForIdle()
    }

    private fun showList() {
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        composeRule.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                FileListFrag(
                    modifier = Modifier,
                    selectMode = SelectMode.Default,
                    selectedList = { emptyList() },
                    selectionActions = { LocalSelectionActions.None },
                    info = SelectionInfoActions(summary = { null }, onShow = {}, onDismiss = {}),
                    transfer = LocalTransferActions(onConfirmTransfer = {}, onEnterUploadMode = {}),
                    onStartMultiSelect = { started += it.path },
                    onSelectOperation = {},
                    onResetSelection = {},
                    onSubmitSelection = { null },
                    onSubmitItem = { null },
                    addToList = {},
                    removeFromList = {},
                    onReplaceSelection = { items -> replaced += items.map { it.path } },
                    childCountsFor = { UnknownChildCounts },
                    remoteSwitchVisible = false,
                    onSwitchToRemote = {},
                    navigateToStorage = {},
                    onOpenSettings = {},
                    onExit = {},
                    viewModel = listViewModel,
                    searchViewModel = searchViewModel
                )
            }
        }
    }

    private fun item(path: String, isDirectory: Boolean) =
        DomainFileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), sizeBytes = null, lastModifiedMillis = 0L)

    private class FixedSearchResult(private val found: DomainFileHolderItem) : FileSearchRepository {
        override fun search(roots: List<String>, query: SearchQuery): Flow<SearchBatch> = flowOf(SearchBatch(listOf(found), emptyList()))
    }

    private object SingleVolume : StorageVolumeRepository {
        override val storageList = MutableStateFlow(listOf(StorageVolumeInfo("/s", 0, 0)))
    }

    private object UnknownChildCounts : ChildCountSource {
        override fun currentOf(directory: FileHolderItem): ChildCountInfo = ChildCountInfo.Loading
        override fun countOf(directory: FileHolderItem): Flow<ChildCountInfo> = emptyFlow()
    }

    private companion object {
        const val LONG_PRESS_MILLIS = 1_000L
    }
}
