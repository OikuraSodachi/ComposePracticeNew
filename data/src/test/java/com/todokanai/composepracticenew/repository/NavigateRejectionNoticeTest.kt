package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.NoticeMessage
import com.todokanai.composepracticenew.data.DataConverter
import com.todokanai.composepracticenew.datasource.LocalFileDataSource
import com.todokanai.composepracticenew.model.NavigateResult
import com.todokanai.composepracticenew.model.OperationNotice
import com.todokanai.composepracticenew.model.SortMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class NavigateRejectionNoticeTest {

    @get:Rule val temp = TemporaryFolder()

    private val notices = OperationNotices()

    private val localFileSystem = LocalFileSystem(LocalFileDataSource(Dispatchers.IO), FakeStorageVolumes())

    private val nav = FileExplorerRepositoryImpl(
        FileListFlowProducer(DataConverter(), object : SortPreferenceRepository {
            override val sortBy = MutableStateFlow(SortMode.BY_DEFAULT)
            override fun saveSortBy(value: SortMode) { sortBy.value = value }
        }),
        appScope = TestScope(),
        started = SharingStarted.Lazily,
        fileSystems = setOf(localFileSystem),
        pathRules = FileSystemPathRules(setOf(localFileSystem)),
        notices = notices
    )

    @Test
    fun `읽을 수 없는 폴더로의 이동을 거부하고 그 폴더 이름과 이유로 알린다`() {
        val missing = File(temp.root, "missing_279").invariantSeparatorsPath

        val result = runBlocking { nav.navigate(missing) }

        assertEquals(NavigateResult.Rejected, result)
        assertEquals(null, nav.listingRequest.value?.path)
        assertEquals(listOf(OperationNotice(NoticeMessage.FolderUnreadable("missing_279", IoResult.ItemFailed(FailureReason.FolderNotListed(ListingRefusal.NOT_FOUND))))), noticesReported())
    }

    @Test
    fun `이동하면 알리지 않는다`() {
        val folder = temp.newFolder("readable").invariantSeparatorsPath

        val result = runBlocking { nav.navigate(folder) }

        assertEquals(NavigateResult.Navigated, result)
        assertEquals(folder, nav.listingRequest.value?.path)
        assertEquals(emptyList<OperationNotice>(), noticesReported())
    }

    private fun noticesReported(): List<OperationNotice> = notices.pending.value.map { it.content }
}
