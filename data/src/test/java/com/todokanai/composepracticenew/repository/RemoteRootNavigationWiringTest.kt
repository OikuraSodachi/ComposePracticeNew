package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.DataConverter
import com.todokanai.composepracticenew.data.ftp.FakeFtpClient
import com.todokanai.composepracticenew.data.ftp.FtpSessionManager
import com.todokanai.composepracticenew.datasource.LocalFileDataSource
import com.todokanai.composepracticenew.di.RepositoryModule
import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.ListingRequest
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.SortMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RemoteRootNavigationWiringTest {

    private val sessions = FtpSessionManager(ConnectionLossNotices(), TestScope(), { FakeFtpClient() })
    private val ftpFileSystem = FtpFileSystem(sessions)
    private val localFileSystem = LocalFileSystem(LocalFileDataSource(), FakeStorageVolumes())
    private val nav = RepositoryModule.provideRemoteFileNavigatorRepository(
        FileListFlowProducer(DataConverter(), object : SortPreferenceRepository {
            override val sortBy = MutableStateFlow(SortMode.BY_DEFAULT)
            override fun saveSortBy(value: SortMode) { sortBy.value = value }
        }),
        appScope = TestScope(),
        fileSystems = setOf(ftpFileSystem, localFileSystem),
        pathRules = FileSystemPathRules(setOf(ftpFileSystem, localFileSystem)),
        notices = OperationNotices()
    )
    private val rootNavigator = RepositoryModule.provideRemoteRootNavigator(nav)

    @Test
    fun `스킴 없는 주소의 루트로 이동한다`() = assertNavigatesToRoot(serverAt("192.168.0.1"), "ftp://192.168.0.1")

    @Test
    fun `스킴을 붙여 저장한 주소의 루트로 이동한다`() = assertNavigatesToRoot(serverAt("ftp://nas.local"), "ftp://nas.local")

    @Test
    fun `탐색 저장소가 루트 이동을 거부하면 배선 오류로 실패한다`() {
        val rejecting = FtpRootNavigator(RejectingNavigator)

        assertThrows(IllegalStateException::class.java) { runBlocking { rejecting.navigateToRoot(serverAt("192.168.0.1")) } }
    }

    private fun assertNavigatesToRoot(item: RemoteStorageItem, expectedRoot: String) {
        runBlocking { rootNavigator.navigateToRoot(item) }

        assertEquals(expectedRoot, nav.currentPath.value)
    }

    private fun serverAt(address: String) = RemoteStorageItem(name = "nas", address = address, port = 21, userId = "", password = "", settings = RemoteProtocolSettings.Ftp("UTF-8"))

    private object RejectingNavigator : FileNavigatorRepository {
        override val currentPath: StateFlow<String?> = MutableStateFlow(null)
        override val listingRequest: StateFlow<ListingRequest?> = MutableStateFlow(null)
        override val directoryListing: StateFlow<DirectoryListing> = MutableStateFlow(DirectoryListing.NoPath)
        override suspend fun navigate(path: String) = NavigateResult.Rejected
        override fun refresh() = Unit
    }
}
