package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.MainDispatcherRule
import com.todokanai.composepracticenew.RecordingFileLauncher
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.SearchBatch
import com.todokanai.composepracticenew.model.SearchQuery
import com.todokanai.composepracticenew.model.StorageVolumeInfo
import com.todokanai.composepracticenew.repository.PathNavigator
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.repository.FileSearchRepository
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SearchStatus
import com.todokanai.composepracticenew.ui.model.SearchUiState
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.usecase.FileSearchUseCase
import com.todokanai.composepracticenew.usecase.OpenFileUseCase
import com.todokanai.inputpolicy.ExhaustLauncher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem
import com.todokanai.composepracticenew.ViewableArchives
import com.todokanai.composepracticenew.usecase.ArchiveViewUseCase

@OptIn(ExperimentalCoroutinesApi::class)
class FileSearchViewModelTest {

    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = UnconfinedTestDispatcher(scheduler)

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val repo = ChannelSearchRepository()
    private val volumes = MutableStateFlow(listOf(StorageVolumeInfo("/storage/0", 0, 0)))
    private val nav = RecordingNavigator()
    private val launcher = RecordingFileLauncher()
    private val archives = ViewableArchives()
    private val navigating = ExhaustLauncher(CoroutineScope(dispatcher))
    private lateinit var viewModel: FileSearchViewModel

    private val music = DomainFileHolderItem(path = "/storage/0/music", isDirectory = true, name = "music", sizeBytes = null, lastModifiedMillis = 0L)
    private val song = DomainFileHolderItem(path = "/storage/0/music/song.mp3", isDirectory = false, name = "song.mp3", sizeBytes = 3, lastModifiedMillis = 0L)

    @Before
    fun setUp() {
        val storage = object : StorageVolumeRepository {
            override val storageList = volumes
        }
        viewModel = FileSearchViewModel(FileSearchUseCase(repo, storage, nav, nav), LocalItemOpener(OpenFileUseCase(nav, launcher, RecordingOperationNotices()), ArchiveViewUseCase(archives)), dispatcher)
        viewModel.open()
    }

    @Test
    fun `입력이 멈추기 전에는 찾지 않고, 멈추면 찾는 대로 결과를 더해 다 훑으면 끝난다`() {
        viewModel.onQueryChange("mus")
        scheduler.advanceTimeBy(299)
        scheduler.runCurrent()
        assertEquals(0, repo.searches.size)
        assertEquals(SearchStatus.Searching, viewModel.state.value?.status)

        passDebounce()
        assertEquals(listOf("mus"), repo.searches.map { it.first.text })
        repo.send(SearchBatch(listOf(music), emptyList()))
        awaitState { it.results.size == 1 }
        repo.send(SearchBatch(listOf(song), emptyList()))
        repo.finish()

        val finished = awaitState { it.status == SearchStatus.Finished }
        assertEquals(listOf(music.path, song.path), finished.results.map { it.item.path })
        assertEquals(listOf("/storage/0", "/storage/0/music"), finished.results.map { it.location })
    }

    @Test
    fun `검색어를 바꾸면 이전 결과를 바로 지우고 이전 검색의 늦은 결과는 더하지 않는다`() {
        viewModel.onQueryChange("mus")
        passDebounce()
        repo.send(SearchBatch(listOf(music), emptyList()))
        awaitState { it.results.size == 1 }
        val previous = repo.searches.last().second

        viewModel.onQueryChange("song")
        assertEquals(SearchUiState(status = SearchStatus.Searching), viewModel.state.value)
        previous.trySend(SearchBatch(listOf(music), emptyList()))
        passDebounce()
        repo.send(SearchBatch(listOf(song), emptyList()))
        repo.finish()

        assertEquals(listOf(song.path), awaitState { it.status == SearchStatus.Finished }.results.map { it.item.path })
    }

    @Test
    fun `빈 검색어는 찾지 않는다`() {
        viewModel.onQueryChange("  ")
        passDebounce()

        assertEquals(0, repo.searches.size)
        assertEquals(SearchUiState(), viewModel.state.value)
    }

    @Test
    fun `검색할 저장소가 없으면 결과 없음이 아니라 저장소 없음이다`() {
        volumes.value = emptyList()

        viewModel.onQueryChange("mus")
        passDebounce()

        assertEquals(SearchStatus.NoStorage, viewModel.state.value?.status)
    }

    @Test
    fun `읽지 못한 항목 수를 묶음마다 더한다`() {
        viewModel.onQueryChange("mus")
        passDebounce()
        repo.send(SearchBatch(emptyList(), listOf(FailedItem("/storage/0/Android/data", FailureReason.Unknown))))
        repo.send(SearchBatch(emptyList(), listOf(FailedItem("/storage/0/a", FailureReason.Unknown), FailedItem("/storage/0/b", FailureReason.Unknown))))
        repo.finish()

        val finished = awaitState { it.status == SearchStatus.Finished }
        assertEquals(3, finished.unreadableCount)
    }

    @Test
    fun `결과가 상한을 넘으면 다 훑은 것이 아니라 상한에서 멈춘 것으로 표시한다`() {
        viewModel.onQueryChange("mus")
        passDebounce()
        val many = List(FileSearchUseCase.MAX_RESULTS + 1) {
            DomainFileHolderItem(path = "/storage/0/mus$it", isDirectory = false, name = "mus$it", sizeBytes = 0, lastModifiedMillis = 0L)
        }
        repo.send(SearchBatch(many, emptyList()))

        val stopped = awaitState { it.status == SearchStatus.LimitReached }
        assertEquals(FileSearchUseCase.MAX_RESULTS, stopped.results.size)
    }

    @Test
    fun `폴더 결과를 누르면 그 폴더로 이동하고 검색을 닫는다`() {
        val result = searchedResults().first { it.isDirectory }

        viewModel.onResultClick(result, SelectMode.Default, navigating)

        assertEquals(listOf(music.path), nav.navigated)
        assertNull(viewModel.state.value)
        assertEquals("", viewModel.query)
    }

    @Test
    fun `이동하는 동안 누른 다른 폴더 결과와 위치 열기는 버린다`() {
        val results = searchedResults()
        val gate = CompletableDeferred<Unit>()
        nav.gate = gate

        viewModel.onResultClick(results.first { it.isDirectory }, SelectMode.Default, navigating)
        viewModel.onResultClick(results.first { it.isDirectory }, SelectMode.Default, navigating)
        viewModel.onOpenLocation(locationOf(results.first { !it.isDirectory }), navigating)
        gate.complete(Unit)

        assertEquals(listOf(music.path), nav.navigated)
        assertNull(viewModel.state.value)
    }

    @Test
    fun `목록이 폴더를 여는 동안 누른 폴더·파일 결과와 위치 열기는 버린다`() {
        val results = searchedResults()
        val folder = results.first { it.isDirectory }
        val file = results.first { !it.isDirectory }
        val listNavigation = CompletableDeferred<Unit>()
        navigating.launch { listNavigation.await() }

        viewModel.onResultClick(folder, SelectMode.Default, navigating)
        viewModel.onResultClick(file, SelectMode.Default, navigating)
        viewModel.onOpenLocation(locationOf(file), navigating)
        listNavigation.complete(Unit)

        assertEquals(emptyList<String>(), nav.navigated)
        assertEquals(emptyList<String>(), launcher.launched)
        assertEquals(2, viewModel.state.value?.results?.size)
    }

    @Test
    fun `검색을 닫으면 끝나지 않은 이동을 취소하고 다시 연 검색을 지우지 않는다`() {
        val gate = CompletableDeferred<Unit>()
        val folder = searchedResults().first { it.isDirectory }
        nav.gate = gate
        viewModel.onResultClick(folder, SelectMode.Default, navigating)

        viewModel.close()
        viewModel.open()
        viewModel.onQueryChange("song")
        gate.complete(Unit)

        assertEquals(emptyList<String>(), nav.navigated)
        assertEquals("song", viewModel.query)
        assertFalse(navigating.isRunning.value)
    }

    @Test
    fun `검색을 닫아도 목록이 시작한 이동은 취소하지 않는다`() {
        val listNavigation = CompletableDeferred<Unit>()
        var finished = false
        navigating.launch { listNavigation.await(); finished = true }

        viewModel.close()
        listNavigation.complete(Unit)

        assertTrue(finished)
    }

    @Test
    fun `폴더 결과로 이동이 거부되면 검색과 결과를 그대로 둔다`() {
        nav.rejected += music.path
        val result = searchedResults().first { it.isDirectory }
        val before = viewModel.state.value

        viewModel.onResultClick(result, SelectMode.Default, navigating)

        awaitRejection()
        assertEquals(emptyList<String>(), nav.navigated)
        assertEquals(before, viewModel.state.value)
        assertEquals("mus", viewModel.query)
    }

    @Test
    fun `위치 열기가 거부되면 검색과 결과를 그대로 둔다`() {
        nav.rejected += "/storage/0/music"
        val file = searchedResults().first { !it.isDirectory }
        val before = viewModel.state.value

        viewModel.onOpenLocation(locationOf(file), navigating)

        awaitRejection()
        assertEquals(before, viewModel.state.value)
    }

    @Test
    fun `기본 모드에서 파일 결과를 누르면 열고 검색은 그대로 둔다`() {
        val result = searchedResults().first { !it.isDirectory }

        viewModel.onResultClick(result, SelectMode.Default, navigating)

        assertEquals(listOf(song.path), launcher.launched)
        assertEquals(2, viewModel.state.value?.results?.size)
    }

    @Test
    fun `내용을 볼 수 있는 압축 파일 결과를 누르면 외부 앱 대신 내용 보기를 요청하고 검색은 그대로 둔다`() {
        val result = searchedResults().first { !it.isDirectory }
        archives.viewable += result.path

        viewModel.onResultClick(result, SelectMode.Default, navigating)

        assertEquals(result.path, runBlocking { viewModel.itemOpener.archiveViewRequest.filterNotNull().first() })
        assertEquals(emptyList<String>(), launcher.launched)
        assertEquals(2, viewModel.state.value?.results?.size)
    }

    @Test
    fun `목적지 확인 중에는 파일 결과를 열지 않고 폴더 결과로는 이동한다`() {
        val results = searchedResults()

        viewModel.onResultClick(results.first { !it.isDirectory }, SelectMode.LocalOperation.Copy, navigating)
        assertEquals(emptyList<String>(), launcher.launched)

        viewModel.onResultClick(results.first { it.isDirectory }, SelectMode.Download(emptyList()), navigating)
        assertEquals(listOf(music.path), nav.navigated)
    }

    @Test
    fun `다중 선택 중에는 결과를 열지도 선택하지도 않는다`() {
        val results = searchedResults()

        results.forEach { viewModel.onResultClick(it, SelectMode.MultiSelect, navigating) }

        assertEquals(emptyList<String>(), launcher.launched)
        assertEquals(emptyList<String>(), nav.navigated)
    }

    @Test
    fun `위치 열기는 항목이 들어 있는 폴더로 이동하고 검색을 닫는다`() {
        val file = searchedResults().first { !it.isDirectory }

        viewModel.onOpenLocation(locationOf(file), navigating)

        assertEquals(listOf("/storage/0/music"), nav.navigated)
        assertNull(viewModel.state.value)
    }

    @Test
    fun `검색을 닫으면 검색어와 결과를 버리고 닫힌 동안의 입력은 무시한다`() {
        viewModel.onQueryChange("mus")
        viewModel.close()

        viewModel.onQueryChange("song")
        passDebounce()

        assertNull(viewModel.state.value)
        assertEquals("", viewModel.query)
        assertEquals(0, repo.searches.size)
    }

    private fun searchedResults(): List<com.todokanai.composepracticenew.ui.model.FileHolderItem> {
        viewModel.onQueryChange("mus")
        passDebounce()
        repo.send(SearchBatch(listOf(music, song), emptyList()))
        repo.finish()
        return awaitState { it.status == SearchStatus.Finished }.results.map { it.item }
    }

    private fun passDebounce() {
        scheduler.advanceTimeBy(300)
        scheduler.runCurrent()
    }

    private fun awaitState(predicate: (SearchUiState) -> Boolean): SearchUiState = runBlocking {
        withTimeout(5_000) { viewModel.state.first { it != null && predicate(it) }!! }
    }

    private fun locationOf(item: FileHolderItem): String =
        viewModel.state.value!!.results.first { it.item == item }.location!!

    private fun awaitRejection() = runBlocking {
        withTimeout(5_000) { nav.rejections.first { it > 0 } }
    }

    private class ChannelSearchRepository : FileSearchRepository {
        val searches = mutableListOf<Pair<SearchQuery, Channel<SearchBatch>>>()

        override fun search(roots: List<String>, query: SearchQuery): Flow<SearchBatch> {
            val channel = Channel<SearchBatch>(Channel.UNLIMITED)
            searches += query to channel
            return channel.receiveAsFlow()
        }

        fun send(batch: SearchBatch) {
            searches.last().second.trySend(batch)
        }

        fun finish() {
            searches.last().second.close()
        }
    }

    private class RecordingNavigator : PathNavigator, StoragePathRules {
        val navigated = mutableListOf<String>()
        val rejected = mutableSetOf<String>()
        val rejections = MutableStateFlow(0)
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun navigate(path: String): NavigateResult {
            gate?.await()
            if (path in rejected) return NavigateResult.Rejected.also { rejections.value++ }
            navigated += path
            return NavigateResult.Navigated
        }

        override fun getParentPath(path: String): String? = path.substringBeforeLast('/', "").ifEmpty { null }
        override fun displayNameOf(path: String): String = path.substringAfterLast('/').ifEmpty { path }
    }
}
