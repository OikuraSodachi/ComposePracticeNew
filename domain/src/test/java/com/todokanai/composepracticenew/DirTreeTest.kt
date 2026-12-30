package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.PathSegment
import com.todokanai.composepracticenew.repository.FileNavigatorRepository
import com.todokanai.composepracticenew.repository.StoragePathRules
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DirTreeTest {

    private val nav = FakeNavigator()
    private val useCase = FileNavigatorUseCase(nav, nav)

    @Test
    fun `현재 경로가 없으면 빈 목록이다`() {
        assertEquals(emptyList<PathSegment>(), currentDirTree())
    }

    @Test
    fun `루트부터 현재 디렉터리까지 마지막 구간을 이름으로 담는다`() {
        nav.moveTo("/storage/emulated/0")

        assertEquals(
            listOf(
                PathSegment("storage", "/storage"),
                PathSegment("emulated", "/storage/emulated"),
                PathSegment("0", "/storage/emulated/0"),
            ),
            currentDirTree()
        )
    }

    @Test
    fun `부모 경로는 저장소가 정한다`() {
        nav.parents = mapOf("ftp://host/dir" to "ftp://host")
        nav.moveTo("ftp://host/dir")

        assertEquals(listOf(PathSegment("host", "ftp://host"), PathSegment("dir", "ftp://host/dir")), currentDirTree())
    }

    @Test
    fun `현재 경로가 바뀔 때마다 다시 계산하고 경로가 없어지면 빈 목록을 낸다`() = runBlocking {
        val emitted = mutableListOf<List<PathSegment>>()
        val collector = launch(Dispatchers.Unconfined) { useCase.dirTree.toList(emitted) }

        nav.moveTo("/a")
        nav.moveTo("/a/b")
        nav.listingRequest.value = null
        collector.cancel()

        assertEquals(
            listOf(
                emptyList(),
                listOf(PathSegment("a", "/a")),
                listOf(PathSegment("a", "/a"), PathSegment("b", "/a/b")),
                emptyList(),
            ),
            emitted
        )
    }

    @Test
    fun `같은 경로를 다시 조회하는 요청으로 바뀌면 경로 표시줄을 다시 내보내지 않는다`() = runBlocking {
        val emitted = mutableListOf<List<PathSegment>>()
        val collector = launch(Dispatchers.Unconfined) { useCase.dirTree.toList(emitted) }

        nav.moveTo("/a")
        nav.moveTo("/a")
        collector.cancel()

        assertEquals(listOf(emptyList(), listOf(PathSegment("a", "/a"))), emitted)
    }

    @Test
    fun `이름은 저장소가 정한다`() {
        nav.parents = mapOf("doc:2" to "doc:1")
        nav.names = mapOf("doc:1" to "사진", "doc:2" to "여행")
        nav.moveTo("doc:2")

        assertEquals(listOf(PathSegment("사진", "doc:1"), PathSegment("여행", "doc:2")), currentDirTree())
    }

    @Test
    fun `현재 경로가 없으면 뒤로 가기가 루트 콜백을 부르지 않는다`() {
        var calledToRoot = false

        runBlocking { useCase.navigateBack { calledToRoot = true } }

        assertEquals(false, calledToRoot)
    }

    private fun currentDirTree(): List<PathSegment> = runBlocking { useCase.dirTree.first() }

    private class FakeNavigator : FileNavigatorRepository, StoragePathRules {
        var parents: Map<String, String>? = null
        override val listingRequest = MutableStateFlow<ListingRequest?>(null)
        override val directoryListing = MutableStateFlow<DirectoryListing>(DirectoryListing.NoPath)
        private var generation = 0L
        fun moveTo(path: String) { listingRequest.value = ListingRequest(path, ++generation) }
        override suspend fun navigate(path: String) = NavigateResult.Navigated
        override fun refresh() {}
        override fun getParentPath(path: String): String? =
            parents?.get(path) ?: path.substringBeforeLast('/').takeIf { parents == null && it.isNotEmpty() && it != path }
        var names: Map<String, String> = emptyMap()
        override fun displayNameOf(path: String): String = names[path] ?: path.substringAfterLast('/').ifEmpty { path }
    }
}
