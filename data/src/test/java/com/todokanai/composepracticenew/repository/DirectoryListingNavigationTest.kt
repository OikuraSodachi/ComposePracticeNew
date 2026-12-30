package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.DataConverter
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ListingFailureReason
import com.todokanai.composepracticenew.model.SortMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DirectoryListingNavigationTest {

    private val sortPreference = object : SortPreferenceRepository {
        override val sortBy = MutableStateFlow(SortMode.BY_DEFAULT)
        override fun saveSortBy(value: SortMode) { sortBy.value = value }
    }
    private val listingProducer = FileListFlowProducer(DataConverter(), sortPreference)
    private var disconnected = false
    private var fetchCount = 0
    private val sharingScopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() = sharingScopes.forEach { it.cancel() }

    @Test
    fun `연결이 끊겨 실패한 경로로 다시 이동하면 다시 조회해 실패 상태가 풀린다`() = runTest {
        val navigation = navigationIn(this)
        disconnected = true
        navigation.navigateToResolved("/root")
        runCurrent()
        assertEquals(ListingFailureReason.CONNECTION_LOST, (navigation.directoryListing.value as DirectoryListing.Failed).reason)

        disconnected = false
        navigation.navigateToResolved("/root")
        runCurrent()

        assertEquals(DirectoryListing.Loaded(navigation.listingRequest.value!!, emptyList(), unreadable = emptyList()), navigation.directoryListing.value)
        assertEquals(2, fetchCount)
    }

    @Test
    fun `새로고침은 같은 경로의 새 요청이다`() = runTest {
        val navigation = navigationIn(this)
        navigation.navigateToResolved("/root")
        runCurrent()
        val before = navigation.listingRequest.value!!

        navigation.refresh()
        runCurrent()

        val after = navigation.listingRequest.value!!
        assertEquals(before.path, after.path)
        assertNotEquals(before, after)
        assertEquals(2, fetchCount)
    }

    @Test
    fun `공유가 멈추면 요청이 바뀌어 남아 있는 목록이 현재 요청의 목록이 아니게 된다`() = runTest {
        val navigation = navigationIn(this, SharingStarted.WhileSubscribed())
        val subscriber = launch { navigation.directoryListing.collect {} }
        navigation.navigateToResolved("/root")
        runCurrent()
        val loaded = navigation.directoryListing.value as DirectoryListing.Loaded
        assertEquals(navigation.listingRequest.value, loaded.request)

        subscriber.cancel()
        runCurrent()

        assertEquals("멈춘 동안 목록은 그대로 남는다", loaded, navigation.directoryListing.value)
        assertNotEquals("남은 목록은 현재 요청의 목록으로 확인되지 않아야 함", navigation.listingRequest.value, loaded.request)
        assertEquals("/root", navigation.listingRequest.value?.path)
    }

    @Test
    fun `초기 경로로 생성하면 생성 중에 바로 공유를 시작해도 초기 요청을 조회한다`() {
        val listed = mutableListOf<String>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        sharingScopes += scope

        val navigation = DirectoryListingNavigation(
            listingProducer, scope, SharingStarted.Eagerly, initialPath = "/start",
            listFiles = { path -> listed += path; IoResult.Success(ListedDirectory(emptyList(), unreadable = emptyList())) }
        )

        assertEquals(listOf("/start"), listed)
        assertEquals("/start", navigation.listingRequest.value?.path)
        assertEquals(DirectoryListing.Loaded(navigation.listingRequest.value!!, emptyList(), unreadable = emptyList()), navigation.directoryListing.value)
    }

    private fun navigationIn(testScope: TestScope, started: SharingStarted = SharingStarted.Eagerly): DirectoryListingNavigation {
        val scope = CoroutineScope(StandardTestDispatcher(testScope.testScheduler))
        sharingScopes += scope
        return DirectoryListingNavigation(listingProducer, scope, started, initialPath = null) { _ ->
            fetchCount++
            if (disconnected) IoResult.ConnectionLost(FailureReason.IoFailed("끊김")) else IoResult.Success(ListedDirectory(emptyList(), unreadable = emptyList()))
        }
    }
}
